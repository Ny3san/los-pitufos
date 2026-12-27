// Plain LoadLibrary injector: injector.exe [pid] [dll]. Without a pid it finds the open Minecraft and its version.
#include <windows.h>
#include <cstdio>
#include <cstdlib>
#include <cwchar>
#include <cwctype>
#include <string>
#include "versions.h"

static int fail(const wchar_t *what) {
    fwprintf(stderr, L"%ls (Windows error %lu)\n", what, GetLastError());
    return 1;
}

struct Games { DWORD pid; int count, others; };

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

/** Counts the game windows of Java that the DLL has a version for; browser tabs do not match. */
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
    std::wstring version = versionIn(title);
    if (!version.empty() && !supported(version)) {
        wprintf(L"Minecraft %ls  pid %lu  not in the DLL\n", version.c_str(), pid);
        games.others++;
        return TRUE;
    }
    // without a version in the title the DLL itself looks inside the game and says so when it does not fit
    wprintf(L"Minecraft %ls  pid %lu  \"%ls\"\n", version.empty() ? L"(version not in the title)" : version.c_str(), pid, title);
    games.pid = pid;
    games.count++;
    return TRUE;
}

static DWORD onlyGame() {
    Games games = {};
    EnumWindows(look, (LPARAM) &games);
    if (games.count == 1) return games.pid;
    fwprintf(stderr, games.count ? L"More than one Minecraft is open: injector.exe <pid>\n"
        : games.others ? L"The DLL works in " VERSION_LIST ".\n" : L"No Minecraft is open. Open it, wait for its window and try again.\n");
    return 0;
}

static int inject(int argc, wchar_t **argv) {
    DWORD pid = argc > 1 ? wcstoul(argv[1], nullptr, 10) : onlyGame();
    if (!pid) return 1;
    std::wstring dll(32768, 0);
    if (argc > 2) {
        dll.resize(GetFullPathNameW(argv[2], (DWORD) dll.size(), dll.data(), nullptr));
    } else { // pitufos.dll next to this program
        dll.resize(GetModuleFileNameW(nullptr, dll.data(), (DWORD) dll.size()));
        dll = dll.substr(0, dll.find_last_of(L'\\') + 1) + L"pitufos.dll";
    }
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
    if (!module) { fwprintf(stderr, L"The process did not load the DLL.\n"); return 1; }
    wprintf(L"Injected into pid %lu\n", pid);
    return 0;
}

int wmain(int argc, wchar_t **argv) {
    int result = inject(argc, argv);
    DWORD self;
    if (GetConsoleProcessList(&self, 1) == 1) system("pause"); // started by a double click: the window would close at once
    return result;
}
