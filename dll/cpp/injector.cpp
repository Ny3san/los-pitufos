// Plain LoadLibrary injector: injector.exe [pid] [dll]. Without a pid it takes the open Minecraft 26.2.
#include <windows.h>
#include <cstdio>
#include <cstdlib>
#include <cwchar>
#include <cwctype>
#include <string>

static int fail(const wchar_t *what) {
    fwprintf(stderr, L"%ls (Windows error %lu)\n", what, GetLastError());
    return 1;
}

struct Games { DWORD pid; int count; };

/** Counts the windows of javaw.exe with "Minecraft 26.2" in the title; other versions and browser tabs do not match. */
static BOOL CALLBACK look(HWND window, LPARAM out) {
    wchar_t title[256] = {}, program[MAX_PATH] = {};
    GetWindowTextW(window, title, 256);
    const wchar_t *version = wcsstr(title, L"Minecraft 26.2");
    if (!IsWindowVisible(window) || !version || version[14] == L'.' || iswdigit(version[14])) return TRUE;
    DWORD pid = 0, length = MAX_PATH;
    GetWindowThreadProcessId(window, &pid);
    HANDLE process = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!process) return TRUE;
    QueryFullProcessImageNameW(process, 0, program, &length);
    CloseHandle(process);
    const wchar_t *name = wcsrchr(program, L'\\');
    if (!name || _wcsicmp(name + 1, L"javaw.exe")) return TRUE;
    wprintf(L"%ls  pid %lu\n", title, pid);
    *(Games *) out = {pid, ((Games *) out)->count + 1};
    return TRUE;
}

static DWORD onlyGame() {
    Games games = {};
    EnumWindows(look, (LPARAM) &games);
    if (games.count == 1) return games.pid;
    fwprintf(stderr, games.count ? L"More than one Minecraft 26.2 is open: injector.exe <pid>\n" : L"No Minecraft 26.2 is open. Open it, wait for its window and try again.\n");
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
    if (!game && GetLastError() == ERROR_INVALID_PARAMETER) return fail(L"No program has this pid; that game was closed. Without a pid the open Minecraft 26.2 is used");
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
