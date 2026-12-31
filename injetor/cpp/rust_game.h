// "Minecraft 1.8.9 Rust" (mc-client) has no JVM that could load the library, so its own code is changed while it runs: ptrace
// stops the game and the start of one function is replaced. A second run finds the change and puts the original back.
#pragma once
#include <dirent.h>
#include <elf.h>
#include <limits.h>
#include <sys/ptrace.h>
#include <sys/user.h>
#include <sys/wait.h>
#include <unistd.h>
#include <cerrno>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <map>
#include <sstream>
#include <string>

namespace rust_game {

/**
 * Fullbright: mc_render::sky::lightmap(...) -> [[u8; 3]; 256] gets the place of its result in rdi, whatever the compiler version.
 * This fills it with white and returns. 16 bytes: two words, and shorter than the part of the function before its first call.
 */
const char LIGHTMAP[] = "9mc_render3sky8lightmap";
const unsigned char WHITE[16] = {
    0x48, 0x89, 0xFA,             // mov rdx, rdi
    0xB9, 0x00, 0x03, 0x00, 0x00, // mov ecx, 768
    0xB0, 0xFF,                   // mov al, 255
    0xF3, 0xAA,                   // rep stosb
    0x48, 0x89, 0xD0,             // mov rax, rdx
    0xC3};                        // ret

inline std::string link(const std::string &path) {
    char to[PATH_MAX];
    ssize_t size = readlink(path.c_str(), to, sizeof to);
    return size < 0 ? "" : std::string(to, size);
}

/** The file name says it; the function decides. */
inline bool named(const std::string &proc) {
    std::string exe = link(proc + "/exe");
    return exe.compare(exe.rfind('/') + 1, 9, "mc-client") == 0;
}

/** Where the function is in the file, 0 without it. {@code exe} is the content of an ELF file, not trusted. */
inline uint64_t find(const std::string &exe) {
    auto at = [&](uint64_t from, uint64_t size) { return from <= exe.size() && size <= exe.size() - from ? exe.data() + from : nullptr; };
    Elf64_Ehdr head;
    if (!at(0, sizeof head)) return 0;
    memcpy(&head, exe.data(), sizeof head);
    if (memcmp(head.e_ident, ELFMAG, SELFMAG) || head.e_ident[EI_CLASS] != ELFCLASS64 || head.e_machine != EM_X86_64) return 0;
    auto section = [&](uint64_t i, Elf64_Shdr &out) {
        const char *from = i < head.e_shnum && head.e_shoff <= exe.size() ? at(head.e_shoff + i * sizeof out, sizeof out) : nullptr;
        if (from) memcpy(&out, from, sizeof out);
        return from != nullptr;
    };
    Elf64_Shdr table, names;
    for (int i = 0; i < head.e_shnum; i++) {
        if (!section(i, table) || table.sh_type != SHT_SYMTAB || !section(table.sh_link, names)) continue;
        const char *symbols = at(table.sh_offset, table.sh_size), *text = at(names.sh_offset, names.sh_size);
        if (!symbols || !text) return 0;
        for (uint64_t n = 0; n + sizeof(Elf64_Sym) <= table.sh_size; n += sizeof(Elf64_Sym)) {
            Elf64_Sym one;
            memcpy(&one, symbols + n, sizeof one);
            if (ELF64_ST_TYPE(one.st_info) != STT_FUNC || one.st_size < sizeof WHITE || one.st_name >= names.sh_size) continue;
            std::string name(text + one.st_name, strnlen(text + one.st_name, names.sh_size - one.st_name));
            size_t end = name.find(LIGHTMAP);
            if (end == std::string::npos) continue;
            std::string rest = name.substr(end + sizeof LIGHTMAP - 1);
            if (!rest.empty() && rest.compare(0, 3, "17h")) continue; // the hash of the older names; anything else is a part of it
            Elf64_Shdr code;
            if (!section(one.st_shndx, code) || one.st_value < code.sh_addr) return 0;
            uint64_t from = one.st_value - code.sh_addr + code.sh_offset;
            return at(from, sizeof WHITE) ? from : 0;
        }
    }
    return 0;
}

/** The address in the running game of a place in its file, 0 when it is not mapped as code. */
inline uint64_t address(const std::string &maps, const std::string &exe, uint64_t place) {
    std::istringstream lines(maps);
    for (std::string line; std::getline(lines, line);) {
        unsigned long from, to, offset;
        char rights[5];
        int path = 0;
        if (sscanf(line.c_str(), "%lx-%lx %4s %lx %*s %*s %n", &from, &to, rights, &offset, &path) < 4 || !path || line.substr(path) != exe) continue;
        if (rights[2] == 'x' && place >= offset && place + sizeof WHITE <= offset + (to - from)) return from + (place - offset);
    }
    return 0;
}

/** Every thread of the game, stopped until this goes away. */
struct Stopped {
    std::map<int, int> threads; // and the signal that each was about to get
    int error = 0;

    explicit Stopped(const std::string &proc) {
        for (bool more = true; more && !error;) { // a thread can start another one meanwhile
            more = false;
            DIR *all = opendir((proc + "/task").c_str());
            while (dirent *one = all ? readdir(all) : nullptr) {
                int id = atoi(one->d_name), state = 0;
                if (id <= 0 || threads.count(id)) continue;
                if (ptrace(PTRACE_SEIZE, id, 0, 0)) {
                    if (errno == ESRCH) continue; // it ended
                    error = errno;
                    break;
                }
                ptrace(PTRACE_INTERRUPT, id, 0, 0);
                if (waitpid(id, &state, __WALL) != id || !WIFSTOPPED(state)) continue;
                threads[id] = state >> 16 == PTRACE_EVENT_STOP ? 0 : WSTOPSIG(state);
                more = true;
            }
            if (all) closedir(all);
        }
        if (threads.empty() && !error) error = ESRCH;
    }
    ~Stopped() { for (auto &one : threads) ptrace(PTRACE_DETACH, one.first, 0, (long) one.second); }

    bool inside(uint64_t from) const {
        for (auto &one : threads) {
            user_regs_struct now;
            if (ptrace(PTRACE_GETREGS, one.first, 0, &now) || (now.rip > from && now.rip < from + sizeof WHITE)) return true;
        }
        return false;
    }
};

/** Switches Fullbright. Returns what went wrong, or nothing and {@code on}. */
inline std::string toggle(int pid, const std::string &proc, const std::string &exe, const std::string &maps, bool &on) {
    uint64_t place = find(exe);
    if (!place) return "This program is neither Minecraft in Java nor Minecraft 1.8.9 Rust, or it was built without the names of its functions (strip).";
    uint64_t to = address(maps, link(proc + "/exe"), place);
    if (!to) return "The code of the game is not where its file says.";
    for (int i = 0; i < 100; i++) {
        {
            Stopped game(proc);
            if (game.error == EPERM) return "Linux does not let one program change another one. Run it with sudo: sudo ./pitufos-linux " + std::to_string(pid);
            if (game.error) return "Could not stop the game: " + std::string(strerror(game.error));
            if (!game.inside(to)) {
                long now[2], next[2];
                for (int n = 0; n < 2; n++) {
                    errno = 0;
                    now[n] = ptrace(PTRACE_PEEKTEXT, pid, to + n * 8, 0);
                    if (errno) return "Could not read the game: " + std::string(strerror(errno));
                }
                on = memcmp(now, WHITE, sizeof WHITE) != 0;
                if (on && memcmp(now, exe.data() + place, sizeof WHITE)) return "Another program already changed this part of the game.";
                memcpy(next, on ? (const char *) WHITE : exe.data() + place, sizeof next);
                for (int n = 0; n < 2; n++) if (ptrace(PTRACE_POKETEXT, pid, to + n * 8, next[n])) {
                    std::string why = strerror(errno);
                    if (n) ptrace(PTRACE_POKETEXT, pid, to, now[0]); // half a change would crash it
                    return "Could not change the game: " + why;
                }
                return "";
            }
        }
        usleep(5000); // the game was in the middle of the function
    }
    return "The game did not leave the function. Try again.";
}

} // namespace rust_game
