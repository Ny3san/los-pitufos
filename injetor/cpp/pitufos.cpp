// The DLL (on Linux the library inside linux.cpp): finds the game's JVM and starts java/dev/pitufos/dll/Boot.java in it. Boot does the work and calls back
// here for what Java cannot do itself: define classes in the game's loader (JNI), read and swap loaded ones (JVMTI).
#ifdef _WIN32
#include <windows.h>
#define READ_ONLY ".section .rdata,\"dr\"\n"
#else
#include <unistd.h>
#include <cstdio>
#define READ_ONLY ".section .rodata,\"a\"\n"
static void Sleep(int ms) { usleep(ms * 1000); }
#endif
#include <jni.h>
#include <jvmti.h>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>
#include "versions.h"

// Written by the weaver, one for each version of the game: the first classes as (name length u32, name, size u32, bytes)*,
// big endian, a zero, then a zip.
#define EMBED(name, id) \
    asm(READ_ONLY ".balign 16\n" \
        ".globl payload_" #id "\npayload_" #id ":\n.incbin \"" PAYLOADS "/" name ".bin\"\n" \
        ".globl payload_end_" #id "\npayload_end_" #id ":\n.text\n"); \
    extern "C" const uint8_t payload_##id[], payload_end_##id[];
FOR_EACH_VERSION(EMBED)

struct Version { const char *name; const uint8_t *start, *end; };
#define ROW(name, id) {name, payload_##id, payload_end_##id},
static const Version versions[] = {FOR_EACH_VERSION(ROW)};

// The Rust library of the mod (native/), linked in as a static library.
extern "C" {
void Java_dev_pitufos_client_nativelib_Native_buildTargets();
void Java_dev_pitufos_client_nativelib_Native_stepParticles();
void Java_dev_pitufos_client_nativelib_Native_buildMenu();
void Java_dev_pitufos_client_nativelib_Native_stepPetals();
void Java_dev_pitufos_client_nativelib_Native_bakeMenuTexture();
void Java_dev_pitufos_client_nativelib_Native_roleTier();
}

static jvmtiEnv *jvmti;

static uint32_t u32(const uint8_t *&at) {
    uint32_t v = uint32_t(at[0]) << 24 | uint32_t(at[1]) << 16 | uint32_t(at[2]) << 8 | at[3];
    at += 4;
    return v;
}

static std::string utf(JNIEnv *env, jstring text) {
    if (!text) return "null";
    const char *chars = env->GetStringUTFChars(text, nullptr);
    std::string out = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(text, chars);
    return out;
}

/** The pending exception with its causes, cleared. Empty when there is none. */
static std::string exception(JNIEnv *env) {
    jthrowable error = env->ExceptionOccurred();
    if (!error) return "";
    env->ExceptionDescribe(); // the full stack goes to the game's error output
    env->ExceptionClear();
    jclass type = env->FindClass("java/lang/Throwable");
    jmethodID text = env->GetMethodID(type, "toString", "()Ljava/lang/String;");
    jmethodID cause = env->GetMethodID(type, "getCause", "()Ljava/lang/Throwable;");
    std::string out;
    for (int i = 0; error && i < 5; i++) {
        out += (i ? "\ncaused by " : "") + utf(env, (jstring) env->CallObjectMethod(error, text));
        error = (jthrowable) env->CallObjectMethod(error, cause);
        env->ExceptionClear();
    }
    return out;
}

// What the JVM shows during current(): the class that is asked for, and where its bytes go.
static std::mutex shownLock;
static JNIEnv *asking;
static std::vector<std::pair<jclass, std::vector<jbyte>>> *shown;

static void JNICALL onClassFile(jvmtiEnv *, JNIEnv *env, jclass loaded, jobject, const char *, jobject, jint size, const unsigned char *bytes, jint *, unsigned char **) {
    if (!loaded || env != asking) return; // a class another thread loads
    for (auto &one : *shown) if (env->IsSameObject(one.first, loaded)) one.second.assign((const jbyte *) bytes, (const jbyte *) bytes + size);
}

static jobjectArray JNICALL current(JNIEnv *env, jclass, jobjectArray classes) {
    std::lock_guard<std::mutex> guard(shownLock);
    jsize count = env->GetArrayLength(classes);
    std::vector<std::pair<jclass, std::vector<jbyte>>> found(count);
    std::vector<jclass> list(count);
    for (jsize i = 0; i < count; i++) list[i] = found[i].first = (jclass) env->GetObjectArrayElement(classes, i);
    jvmtiEventCallbacks callbacks = {};
    callbacks.ClassFileLoadHook = onClassFile;
    shown = &found;
    asking = env;
    jvmti->SetEventCallbacks(&callbacks, sizeof callbacks);
    jvmti->SetEventNotificationMode(JVMTI_ENABLE, JVMTI_EVENT_CLASS_FILE_LOAD_HOOK, nullptr);
    // Changes nothing, but shows the bytes. All at once, as every call stops the game; one by one only for what a refusal left out.
    jvmti->RetransformClasses(count, list.data());
    for (jsize i = 0; i < count; i++) if (found[i].second.empty()) jvmti->RetransformClasses(1, &list[i]);
    jvmti->SetEventNotificationMode(JVMTI_DISABLE, JVMTI_EVENT_CLASS_FILE_LOAD_HOOK, nullptr);
    asking = nullptr;
    jobjectArray out = env->NewObjectArray(count, env->FindClass("[B"), nullptr);
    for (jsize i = 0; out && i < count; i++) {
        auto &bytes = found[i].second;
        if (bytes.empty()) continue;
        jbyteArray array = env->NewByteArray((jsize) bytes.size());
        if (!array) return nullptr;
        env->SetByteArrayRegion(array, 0, (jsize) bytes.size(), bytes.data());
        env->SetObjectArrayElement(out, i, array);
        env->DeleteLocalRef(array);
    }
    return out;
}

static jclass JNICALL define(JNIEnv *env, jclass, jstring name, jobject loader, jbyteArray bytes) {
    std::vector<jbyte> data(env->GetArrayLength(bytes));
    env->GetByteArrayRegion(bytes, 0, (jsize) data.size(), data.data());
    return env->DefineClass(utf(env, name).c_str(), loader, data.data(), (jsize) data.size());
}

static void JNICALL linkRust(JNIEnv *env, jclass, jclass natives) {
    JNINativeMethod rust[] = {
        {(char *) "buildTargets", (char *) "(JIJJJJ)J", (void *) Java_dev_pitufos_client_nativelib_Native_buildTargets},
        {(char *) "stepParticles", (char *) "(JIFF)V", (void *) Java_dev_pitufos_client_nativelib_Native_stepParticles},
        {(char *) "buildMenu", (char *) "(JIJ)I", (void *) Java_dev_pitufos_client_nativelib_Native_buildMenu},
        {(char *) "stepPetals", (char *) "(JIFF)V", (void *) Java_dev_pitufos_client_nativelib_Native_stepPetals},
        {(char *) "roleTier", (char *) "(JJ)I", (void *) Java_dev_pitufos_client_nativelib_Native_roleTier},
        {(char *) "bakeMenuTexture", (char *) "(JIIZ)V", (void *) Java_dev_pitufos_client_nativelib_Native_bakeMenuTexture},
    };
    env->RegisterNatives(natives, rust, sizeof(rust) / sizeof(rust[0]));
}

static jstring JNICALL redefine(JNIEnv *env, jclass, jobjectArray classes, jobjectArray bytes) {
    jsize count = env->GetArrayLength(classes);
    std::vector<jvmtiClassDefinition> changes(count);
    std::vector<std::vector<unsigned char>> data(count);
    for (jsize i = 0; i < count; i++) {
        auto array = (jbyteArray) env->GetObjectArrayElement(bytes, i);
        data[i].resize(env->GetArrayLength(array));
        env->GetByteArrayRegion(array, 0, (jsize) data[i].size(), (jbyte *) data[i].data());
        env->DeleteLocalRef(array);
        changes[i] = {(jclass) env->GetObjectArrayElement(classes, i), (jint) data[i].size(), data[i].data()};
    }
    jvmtiError error = jvmti->RedefineClasses(count, changes.data());
    if (error == JVMTI_ERROR_NONE) return nullptr;
    char *name = nullptr;
    jvmti->GetErrorName(error, &name);
    std::string text = std::string("The JVM refused the changed classes: ") + (name ? name : std::to_string(error).c_str());
    if (name) jvmti->Deallocate((unsigned char *) name);
    return env->NewStringUTF(text.c_str());
}

/** The "id" in the version.json of the game, empty when it has none (before 1.14). */
static std::string versionFile(JNIEnv *env, jobject loader) {
    jclass type = env->FindClass("java/lang/ClassLoader"), streams = env->FindClass("java/io/InputStream");
    jobject in = env->CallObjectMethod(loader, env->GetMethodID(type, "getResourceAsStream", "(Ljava/lang/String;)Ljava/io/InputStream;"), env->NewStringUTF("version.json"));
    jmethodID read = in ? env->GetMethodID(streams, "readAllBytes", "()[B") : nullptr; // Java 9
    auto bytes = read ? (jbyteArray) env->CallObjectMethod(in, read) : nullptr;
    if (env->ExceptionCheck() || !bytes) { env->ExceptionClear(); return ""; }
    std::string text(env->GetArrayLength(bytes), 0);
    env->GetByteArrayRegion(bytes, 0, (jsize) text.size(), (jbyte *) &text[0]);
    size_t from = text.find("\"id\"");
    if (from != std::string::npos) from = text.find('"', text.find(':', from));
    size_t to = from == std::string::npos ? from : text.find('"', from + 1);
    return to == std::string::npos ? "" : text.substr(from + 1, to - from - 1);
}

/** The class loader of the running game, or null with a reason in {@code error}. {@code ornithe}: 1.8.9 on Fabric, by its class names. */
static jobject findLoader(JNIEnv *env, std::string &error, bool &ornithe) {
    for (int tries = 0; tries < 600; tries++, Sleep(100)) { // the DLL may arrive while the game still starts
        jint count = 0;
        jclass *classes = nullptr;
        if (jvmti->GetLoadedClasses(&count, &classes) != JVMTI_ERROR_NONE) break;
        jobject loader = nullptr;
        for (jint i = 0; i < count; i++) {
            char *signature = nullptr;
            if (jvmti->GetClassSignature(classes[i], &signature, nullptr) == JVMTI_ERROR_NONE) {
                std::string name = signature;
                if (name.rfind("Lnet/minecraft/unmapped/C_", 0) == 0) ornithe = true;
                // the second one is its name on Fabric before 26.1
                if (name == "Lnet/minecraft/client/Minecraft;" || name == "Lnet/minecraft/class_310;") jvmti->GetClassLoader(classes[i], &loader);
                if (name == "Ldev/pitufos/client/PitufosClient;") error = "Los Pitufos is already loaded in this game. If its .jar is in the mods folder, take it out and start the game again.";
                jvmti->Deallocate((unsigned char *) signature);
            }
            if (!loader || !env->IsSameObject(loader, classes[i])) env->DeleteLocalRef(classes[i]);
        }
        jvmti->Deallocate((unsigned char *) classes);
        if (!error.empty()) return nullptr;
        if (loader) return loader;
    }
    error = "No Minecraft was found in this program. The DLL works in " VERSION_LIST ".";
    return nullptr;
}

/** Returns the reason when it fails. */
static std::string inject(JNIEnv *env) {
    std::string error;
    bool ornithe = false;
    jobject loader = findLoader(env, error, ornithe);
    if (!loader) return error;

    std::string running = versionFile(env, loader);
    if (running.empty() && ornithe) running = "1.8.9";
    const Version *version = nullptr;
    for (const Version &one : versions) if (running == one.name) version = &one;
    if (!version) return "This game is Minecraft " + (running.empty() ? "of an old version without Fabric" : running) + ". The DLL works in " VERSION_LIST ".";

    jclass boot = nullptr;
    const uint8_t *at = version->start;
    while (uint32_t length = u32(at)) { // the last one is Boot
        std::string name((const char *) at, length);
        at += length;
        uint32_t size = u32(at);
        boot = env->DefineClass(name.c_str(), loader, (const jbyte *) at, (jsize) size);
        if (!boot) { // an earlier try that failed left it in the game: go on with that one
            std::string reason = exception(env), dotted = name;
            for (char &c : dotted) if (c == '/') c = '.';
            boot = (jclass) env->CallObjectMethod(loader, env->GetMethodID(env->FindClass("java/lang/ClassLoader"), "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;"), env->NewStringUTF(dotted.c_str()));
            env->ExceptionClear();
            if (!boot) return "Could not define " + name + ": " + reason;
        }
        at += size;
    }

    JNINativeMethod own[] = {
        {(char *) "redefine", (char *) "([Ljava/lang/Class;[[B)Ljava/lang/String;", (void *) redefine},
        {(char *) "current", (char *) "([Ljava/lang/Class;)[[B", (void *) current},
        {(char *) "define", (char *) "(Ljava/lang/String;Ljava/lang/ClassLoader;[B)Ljava/lang/Class;", (void *) define},
        {(char *) "link", (char *) "(Ljava/lang/Class;)V", (void *) linkRust},
    };
    if (env->RegisterNatives(boot, own, 4)) return "Could not register the native methods: " + exception(env);

    jmethodID start = env->GetStaticMethodID(boot, "start", "(Ljava/nio/ByteBuffer;)V");
    jobject payload = env->NewDirectByteBuffer((void *) at, version->end - at);
    if (start && payload) env->CallStaticVoidMethod(boot, start, payload);
    return exception(env);
}

/** On a thread that Java knows. Returns the reason when it fails. */
static std::string enter(JavaVM *vm, JNIEnv *env) {
    jvmtiCapabilities wanted = {};
    wanted.can_redefine_classes = 1;
    wanted.can_retransform_classes = 1;
    if (vm->GetEnv((void **) &jvmti, JVMTI_VERSION_1_2) != JNI_OK || jvmti->AddCapabilities(&wanted) != JVMTI_ERROR_NONE) return "This JVM cannot change loaded classes.";
    return inject(env);
}

#ifdef _WIN32
static DWORD WINAPI run(LPVOID) {
    std::string error;
    HMODULE jvm = GetModuleHandleW(L"jvm.dll");
    auto created = jvm ? (jint(JNICALL *)(JavaVM **, jsize, jsize *)) (void *) GetProcAddress(jvm, "JNI_GetCreatedJavaVMs") : nullptr;
    JavaVM *vm = nullptr;
    jsize count = 0;
    JNIEnv *env = nullptr;
    if (!created || created(&vm, 1, &count) != JNI_OK || count == 0) {
        error = "There is no Java in this process. Inject into the javaw.exe of the open game.";
    } else if (vm->AttachCurrentThreadAsDaemon((void **) &env, nullptr) != JNI_OK) {
        error = "Could not attach to the JVM.";
    } else {
        error = enter(vm, env);
        vm->DetachCurrentThread();
    }
    if (!error.empty()) MessageBoxA(nullptr, error.c_str(), "Los Pitufos", MB_ICONERROR | MB_SETFOREGROUND);
    return 0;
}

BOOL WINAPI DllMain(HINSTANCE self, DWORD reason, LPVOID) {
    if (reason == DLL_PROCESS_ATTACH) {
        DisableThreadLibraryCalls(self);
        HANDLE thread = CreateThread(nullptr, 0, run, nullptr, 0, nullptr); // JNI is not allowed under the loader lock
        if (!thread) return FALSE;
        CloseHandle(thread);
    }
    return TRUE;
}
#else
/** The JVM calls this when linux.cpp asks it to load the library. {@code report}: the file for the reason when it fails. */
extern "C" JNIEXPORT jint JNICALL Agent_OnAttach(JavaVM *vm, char *report, void *) {
    JNIEnv *env = nullptr;
    std::string error = vm->GetEnv((void **) &env, JNI_VERSION_1_8) == JNI_OK ? enter(vm, env) : "Could not attach to the JVM.";
    if (error.empty()) return 0;
    if (FILE *out = report ? fopen(report, "w") : nullptr) {
        fputs(error.c_str(), out);
        fclose(out);
    }
    return 1;
}
#endif
