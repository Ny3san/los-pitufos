// Plain LoadLibrary injector: injector.exe [pid] [dll]. Without a pid it lists the open Minecraft windows and asks which one.
// Without a dll it uses pitufos.dll next to it, first fetching the newest one from the Worker (download.js) when there is one.
#include <windows.h>
#include <wininet.h>
#include <cstdio>
#include <cstdlib>
#include <cwchar>
#include <cwctype>
#include <fstream>
#include <sstream>
#include <string>
#include <vector>
#include "versions.h"

static const wchar_t *SERVER = L"https://pitufos-cosmetics.pitufosclient.workers.dev/download/";

static int fail(const wchar_t *what) {
    fwprintf(stderr, L"%ls (Windows error %lu)\n", what, GetLastError());
    return 1;
}

struct Game { DWORD pid; std::wstring version, title; };
struct Games { std::vector<Game> found; int others; };

/** The version in a title like "Minecraft* 1.21.11 - Singleplayer"; empty when it has none. */
static std::wstring versionIn(const wchar_t *title) {
    const wchar_t *at = wcsstr(title, L"Minecraft"), *end;
    if (!at) return L"";
    for (at += 9; *at == L'*' || *at == L' '; at++) {}
    for (end = at; iswdigit(*end) || *end == L'.'; end++) {}
    return std::wstring(at, end);
}

static bool supported(const std::wstring &version) {
#define SAME(name, id) if (version == L"" name) return true;
    FOR_EACH_VERSION(SAME)
    return false;
}

/** The game windows of Java that the DLL has a version for; browser tabs do not match. */
static BOOL CALLBACK look(HWND window, LPARAM out) {
    wchar_t title[256] = {}, kind[64] = {}, program[MAX_PATH] = {};
    GetWindowTextW(window, title, 256);
    GetClassNameW(window, kind, 64);
    // the windows of GLFW and of LWJGL 2 (1.8.9); a mod may have changed the title, so that alone does not decide
    if (!IsWindowVisible(window) || (wcscmp(kind, L"GLFW30") && wcscmp(kind, L"LWJGL") && !wcsstr(title, L"Minecraft"))) return TRUE;
    DWORD pid = 0, length = MAX_PATH;
    GetWindowThreadProcessId(window, &pid);
    HANDLE process = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!process) return TRUE;
    QueryFullProcessImageNameW(process, 0, program, &length);
    CloseHandle(process);
    const wchar_t *name = wcsrchr(program, L'\\');
    if (!name || (_wcsicmp(name + 1, L"javaw.exe") && _wcsicmp(name + 1, L"java.exe"))) return TRUE;
    Games &games = *(Games *) out;
    for (const Game &g : games.found) if (g.pid == pid) return TRUE;
    std::wstring version = versionIn(title);
    if (!version.empty() && !supported(version)) {
        wprintf(L"Minecraft %ls  pid %lu  not in the DLL\n", version.c_str(), pid);
        games.others++;
        return TRUE;
    }
    // without a version in the title the DLL itself looks inside the game and says so when it does not fit
    games.found.push_back({pid, version.empty() ? L"(version not in the title)" : version, title});
    return TRUE;
}

/** The body of an https address, empty when it could not be read. */
static std::string get(const std::wstring &address) {
    std::string body;
    HINTERNET net = InternetOpenW(L"PitufosInjector", INTERNET_OPEN_TYPE_PRECONFIG, nullptr, nullptr, 0);
    HINTERNET file = net ? InternetOpenUrlW(net, address.c_str(), nullptr, 0, INTERNET_FLAG_RELOAD | INTERNET_FLAG_NO_CACHE_WRITE | INTERNET_FLAG_SECURE, 0) : nullptr;
    DWORD status = 0, size = sizeof status;
    if (file && HttpQueryInfoW(file, HTTP_QUERY_STATUS_CODE | HTTP_QUERY_FLAG_NUMBER, &status, &size, nullptr) && status == 200) {
        char part[65536];
        for (DWORD count; InternetReadFile(file, part, sizeof part, &count) && count;) body.append(part, count);
    }
    if (file) InternetCloseHandle(file);
    if (net) InternetCloseHandle(net);
    return body;
}

static std::string readFile(const std::wstring &path) {
    std::ifstream in(path.c_str(), std::ios::binary);
    std::stringstream out;
    out << in.rdbuf();
    std::string text = out.str();
    while (!text.empty() && isspace((unsigned char) text.back())) text.pop_back();
    return text;
}

/** Puts the DLL of the newest release next to this program; a DLL that compilar.bat built ("local") stays. */
static void update(const std::wstring &dll) {
    std::wstring stamp = dll + L".version", fresh = dll + L".new";
    std::string mine = readFile(stamp);
    if (mine == "local") return;
    std::string newest = get(std::wstring(SERVER) + L"pitufos.dll/version");
    bool have = GetFileAttributesW(dll.c_str()) != INVALID_FILE_ATTRIBUTES;
    if (newest.empty()) { if (have) wprintf(L"Could not look for a new DLL; using the one here.\n"); return; }
    if (newest == mine && have) return;
    wprintf(L"Downloading the new DLL...\n");
    std::string body = get(std::wstring(SERVER) + L"pitufos.dll");
    if (body.size() < 1 << 20 || body.compare(0, 2, "MZ")) { wprintf(L"The download failed; using the DLL here.\n"); return; }
    std::ofstream(fresh.c_str(), std::ios::binary).write(body.data(), body.size());
    // a game that loaded the old DLL keeps it open: Windows lets it be renamed, not replaced
    if (!MoveFileExW(fresh.c_str(), dll.c_str(), MOVEFILE_REPLACE_EXISTING)) {
        MoveFileExW(dll.c_str(), (dll + L".old").c_str(), MOVEFILE_REPLACE_EXISTING);
        if (!MoveFileExW(fresh.c_str(), dll.c_str(), 0)) { wprintf(L"Could not replace the DLL; using the one here.\n"); return; }
    }
    std::ofstream(stamp.c_str(), std::ios::binary) << newest;
    wprintf(L"DLL updated.\n");
}

static int inject(DWORD pid, const std::wstring &dll) {
    if (GetFileAttributesW(dll.c_str()) == INVALID_FILE_ATTRIBUTES) return fail(L"DLL not found");
    HANDLE game = OpenProcess(PROCESS_CREATE_THREAD | PROCESS_QUERY_INFORMATION | PROCESS_VM_OPERATION | PROCESS_VM_WRITE | PROCESS_VM_READ, FALSE, pid);
    if (!game && GetLastError() == ERROR_INVALID_PARAMETER) return fail(L"No program has this pid; that game was closed. Without a pid the open Minecraft is used");
    if (!game) return fail(L"Could not open the process; if the game runs as administrator, run this as administrator too");
    SIZE_T size = (dll.size() + 1) * sizeof(wchar_t);
    void *path = VirtualAllocEx(game, nullptr, size, MEM_COMMIT | MEM_RESERVE, PAGE_READWRITE);
    if (!path || !WriteProcessMemory(game, path, dll.c_str(), size, nullptr)) return fail(L"Could not write to the process");
    auto load = (LPTHREAD_START_ROUTINE) (void *) GetProcAddress(GetModuleHandleW(L"kernel32.dll"), "LoadLibraryW");
    HANDLE thread = CreateRemoteThread(game, nullptr, 0, load, path, 0, nullptr);
    if (!thread) return fail(L"Could not start a thread in the process");
    WaitForSingleObject(thread, INFINITE);
    DWORD module = 0;
    GetExitCodeThread(thread, &module); // the lower half of the module's address
    VirtualFreeEx(game, path, 0, MEM_RELEASE);
    CloseHandle(thread);
    CloseHandle(game);
    if (!module) { fwprintf(stderr, L"The process did not load the DLL.\n"); return 1; }
    wprintf(L"Injected into pid %lu\n", pid);
    return 0;
}

/** Asks which game; 0 closes. Enter picks the first. */
static size_t pick(const std::vector<Game> &games, bool again) {
    for (size_t i = 0; i < games.size(); i++) wprintf(L"  %zu) Minecraft %ls  pid %lu  \"%ls\"\n", i + 1, games[i].version.c_str(), games[i].pid, games[i].title.c_str());
    wprintf(again ? L"Inject into another one? Number, or Enter to close: " : L"Which one? Number, Enter for 1: ");
    wchar_t line[32] = {};
    if (!fgetws(line, 32, stdin)) return 0;
    if (line[0] == L'\n' || !line[0]) return again ? 0 : 1;
    size_t n = wcstoul(line, nullptr, 10);
    return n <= games.size() ? n : 0;
}

static int run(int argc, wchar_t **argv) {
    if (GetProcAddress(GetModuleHandleW(L"ntdll.dll"), "wine_get_version"))
        return fwprintf(stderr, L"This is Linux (Wine): the game there is not a Windows program. Use pitufos-linux.\n"), 1;
    std::wstring dll(32768, 0);
    if (argc > 2) {
        dll.resize(GetFullPathNameW(argv[2], (DWORD) dll.size(), dll.data(), nullptr));
    } else { // pitufos.dll next to this program
        dll.resize(GetModuleFileNameW(nullptr, dll.data(), (DWORD) dll.size()));
        dll = dll.substr(0, dll.find_last_of(L'\\') + 1) + L"pitufos.dll";
        update(dll);
    }
    if (argc > 1) return inject(wcstoul(argv[1], nullptr, 10), dll);
    Games games = {};
    EnumWindows(look, (LPARAM) &games);
    if (games.found.empty()) {
        fwprintf(stderr, games.others ? L"The DLL works in " VERSION_LIST ".\n" : L"No Minecraft is open. Open it, wait for its window and try again.\n");
        return 1;
    }
    if (games.found.size() == 1) return inject(games.found[0].pid, dll);
    // more than one game: stay open until each one that should have the mod has it
    int result = 0;
    for (bool again = false; !games.found.empty(); again = true) {
        size_t n = pick(games.found, again);
        if (!n) break;
        result = inject(games.found[n - 1].pid, dll);
        if (!result) games.found.erase(games.found.begin() + (n - 1));
    }
    return result;
}

int wmain(int argc, wchar_t **argv) {
    int result = run(argc, argv);
    DWORD self;
    if (result && GetConsoleProcessList(&self, 1) == 1) system("pause"); // started by a double click: keep the error in sight
    return result;
}
