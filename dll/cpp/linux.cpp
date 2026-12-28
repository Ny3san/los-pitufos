// The Linux program: pitufos-linux [pid]. Holds the library of pitufos.cpp and asks the JVM of the open game to load it, the
// way jcmd does (the attach socket of HotSpot), so it needs neither root nor ptrace. Without a pid it finds the game.
// Minecraft 1.8.9 Rust has no JVM: see rust_game.h.
#include <dirent.h>
#include <signal.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <unistd.h>
#include <cerrno>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <sstream>
#include <string>
#include <vector>
#include "rust_game.h"
#include "versions.h"

asm(".section .rodata,\"a\"\nlibrary:\n.incbin \"" LIBRARY "\"\nlibrary_end:\n.text\n");
extern "C" const char library[], library_end[];

static int fail(const std::string &what) {
    fprintf(stderr, "%s\n", what.c_str());
    return 1;
}

static std::string read(const std::string &path) {
    std::ifstream in(path, std::ios::binary);
    std::stringstream out;
    out << in.rdbuf();
    return out.str();
}

/** The last word of a line in /proc/<pid>/status. */
static std::string status(const std::string &proc, const char *key) {
    std::istringstream lines(read(proc + "/status"));
    for (std::string line; std::getline(lines, line);) if (line.rfind(key, 0) == 0) return line.substr(line.find_last_of(" \t") + 1);
    return "";
}

static bool mine(const std::string &proc) {
    struct stat info;
    return stat(proc.c_str(), &info) == 0 && info.st_uid == geteuid();
}

/** Java with LWJGL, the window library of every Minecraft, or the client written in Rust. */
static std::vector<int> games() {
    std::vector<int> found;
    DIR *all = opendir("/proc");
    while (dirent *one = all ? readdir(all) : nullptr) {
        int pid = atoi(one->d_name);
        std::string proc = "/proc/" + std::to_string(pid);
        if (pid <= 0) continue;
        if (rust_game::named(proc)) { // sudo can change the game of another user
            if (mine(proc) || !geteuid()) found.push_back(pid);
            continue;
        }
        if (!mine(proc)) continue;
        std::string maps = read(proc + "/maps");
        if (maps.find("/libjvm.so") != std::string::npos && maps.find("liblwjgl") != std::string::npos) found.push_back(pid);
    }
    if (all) closedir(all);
    return found;
}

static int dial(const std::string &path) {
    sockaddr_un address = {};
    address.sun_family = AF_UNIX;
    if (path.size() >= sizeof address.sun_path) return -1;
    memcpy(address.sun_path, path.c_str(), path.size());
    int socket = ::socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (socket >= 0 && connect(socket, (sockaddr *) &address, sizeof address) == 0) return socket;
    if (socket >= 0) close(socket);
    return -1;
}

/** Opens the JVM's attach socket; the JVM makes it when it gets SIGQUIT and finds the .attach_pid file. */
static int attach(int pid, const std::string &tmp, const std::string &inner) {
    std::string path = tmp + "/.java_pid" + inner;
    int socket = dial(path);
    if (socket >= 0) return socket;
    // a program that does not catch SIGQUIT would close
    if (!(strtoull(status("/proc/" + std::to_string(pid), "SigCgt:").c_str(), nullptr, 16) >> (SIGQUIT - 1) & 1)) return -1;
    std::string wish = tmp + "/.attach_pid" + inner;
    std::ofstream(wish).flush();
    kill(pid, SIGQUIT);
    for (int i = 0; i < 100 && socket < 0; i++) {
        usleep(100000);
        socket = dial(path);
    }
    unlink(wish.c_str());
    return socket;
}

/** Sends the load command and waits for the answer: the library works until the mod runs. */
static std::string load(int socket, const std::string &file, const std::string &report) {
    std::string answer, ask;
    for (const std::string &part : {std::string("1"), std::string("load"), file, std::string("true"), report}) ask += part + '\0';
    for (size_t sent = 0; sent < ask.size();) {
        ssize_t count = send(socket, ask.data() + sent, ask.size() - sent, MSG_NOSIGNAL);
        if (count <= 0) return "The game closed the connection.";
        sent += count;
    }
    char part[4096];
    for (ssize_t count; (count = ::read(socket, part, sizeof part)) > 0;) answer.append(part, count);
    // "0", then "return code: 0"; Java 8 has the code alone in the second line
    if (answer == "0\n0\n" || (answer.rfind("0\n", 0) == 0 && answer.find("return code: 0") != std::string::npos)) return "";
    return answer.empty() ? "The game closed while the mod was loading." : "Java did not load the mod: " + answer;
}

int main(int argc, char **argv) {
    int pid = argc > 1 ? atoi(argv[1]) : 0;
    if (argc > 1 && pid <= 0) return fail("Use: pitufos-linux [pid]");
    if (!pid) {
        std::vector<int> found = games();
        if (found.empty()) return fail("No Minecraft is open. Open it, wait for its window and try again, with the same user and without sudo.");
        if (found.size() > 1) {
            for (int one : found) printf("pid %d\n", one);
            return fail("More than one Minecraft is open: pitufos-linux <pid>");
        }
        pid = found[0];
    }
    std::string proc = "/proc/" + std::to_string(pid);
    if (std::string maps = read(proc + "/maps"); !maps.empty() && maps.find("/libjvm.so") == std::string::npos) {
        bool on = false;
        std::string error = rust_game::toggle(pid, proc, read(proc + "/exe"), maps, on);
        if (!error.empty()) return fail(error);
        printf("Minecraft 1.8.9 Rust  pid %d  Fullbright %s. Run this again to turn it %s.\n", pid, on ? "on" : "off", on ? "off" : "on");
        return 0;
    }
    if (!mine(proc)) return fail("No program of your user has this pid. Run this with the same user as the game, without sudo.");

    // a launcher in Flatpak has its own /tmp and its own pids
    std::string root = proc + "/root", inner = status(proc, "NSpid:");
    if (inner.empty()) inner = std::to_string(pid);
    std::string folder = root + "/tmp/pitufos-XXXXXX";
    if (!mkdtemp(&folder[0])) return fail("Could not write to the /tmp of the game: " + std::string(strerror(errno)));
    std::string file = folder + "/pitufos.so", report = folder + "/error.txt", error;
    std::ofstream out(file, std::ios::binary);
    out.write(library, library_end - library);
    out.close();
    if (!out) {
        error = "Could not write to the /tmp of the game; is the disk full?";
    } else {
        printf("Minecraft  pid %d  loading...\n", pid);
        fflush(stdout);
        int socket = attach(pid, root + "/tmp", inner);
        if (socket < 0) {
            error = "Java did not answer. If the game has -XX:+DisableAttachMechanism in its Java arguments, take it out.";
        } else {
            error = load(socket, file.substr(root.size()), report.substr(root.size()));
            close(socket);
            std::string reason = read(report);
            if (!reason.empty()) error = reason;
        }
    }
    unlink(file.c_str());
    unlink(report.c_str());
    rmdir(folder.c_str());
    if (!error.empty()) return fail(error);
    printf("Los Pitufos is running. Right Shift opens the menu inside a world.\n");
    return 0;
}
