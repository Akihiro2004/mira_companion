/* Mira.exe: runs Mira inside this very process, once. A second start calls her. --quit: she says goodbye (the installer asks for it). --updated: tells her she is new. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <shobjidl.h>
#include <wchar.h>
#include <jni.h>

typedef jint (JNICALL *Create)(JavaVM **, void **, void *);
static BOOL updated;

static int fail(const wchar_t *why) {
    MessageBoxW(NULL, why, L"Mira", MB_ICONERROR | MB_SETFOREGROUND);
    return 1;
}

static DWORD WINAPI run(LPVOID none) {
    SetDllDirectoryW(L"jre\\bin");
    wchar_t dll[MAX_PATH + 40], here[MAX_PATH];
    GetCurrentDirectoryW(MAX_PATH, here);
    swprintf(dll, MAX_PATH + 40, L"%ls\\jre\\bin\\server\\jvm.dll", here);
    HMODULE jvm = LoadLibraryExW(dll, NULL, LOAD_WITH_ALTERED_SEARCH_PATH);
    Create create = jvm ? (Create) GetProcAddress(jvm, "JNI_CreateJavaVM") : NULL;
    if (!create) return fail(L"Some of Mira's files are missing. Please install her again.");
    JavaVMOption o[] = {
        {"-Djava.class.path=Mira.jar"}, {"-Dfile.encoding=UTF-8"}, {"-Dmira.exe=Mira.exe"}, {"-Xms32m"}, {"-Xmx640m"}, {"-XX:+UseSerialGC"},
        {"-XX:SoftRefLRUPolicyMSPerMB=40"}, {"-XX:MaxNewSize=12m"}, {"-XX:TieredStopAtLevel=1"},
        {"-Dsun.java2d.d3d=false"}, {"-XX:MinHeapFreeRatio=10"}, {"-XX:MaxHeapFreeRatio=30"}, {"-Dmira.updated=true"}};
    JavaVMInitArgs a = {JNI_VERSION_1_8, sizeof o / sizeof *o - !updated, o, JNI_TRUE};
    JavaVM *vm; JNIEnv *e;
    if (create(&vm, (void **) &e, &a) != JNI_OK) return fail(L"Mira could not start. There may not be enough free memory: close a few programs and try again.");
    jclass main = (*e)->FindClass(e, "mira/engine/Main"), text = (*e)->FindClass(e, "java/lang/String");
    jmethodID m = main ? (*e)->GetStaticMethodID(e, main, "main", "([Ljava/lang/String;)V") : NULL;
    if (!m) return fail(L"Some of Mira's files are damaged. Please install her again.");
    (*e)->CallStaticVoidMethod(e, main, m, (*e)->NewObjectArray(e, 0, text, NULL));
    (*vm)->DestroyJavaVM(vm);                                   /* waits until she has gone */
    return 0;
}

int WINAPI wWinMain(HINSTANCE me, HINSTANCE none, PWSTR line, int show) {
    BOOL quit = wcsstr(line, L"--quit") != NULL;
    updated = wcsstr(line, L"--updated") != NULL;

    wchar_t dir[MAX_PATH]; DWORD n = GetModuleFileNameW(NULL, dir, MAX_PATH);
    if (!n || n >= MAX_PATH) return fail(L"Mira is in a folder with too long a name.");
    *wcsrchr(dir, L'\\') = 0;
    BOOL lost = FALSE; WideCharToMultiByte(CP_ACP, WC_NO_BEST_FIT_CHARS, dir, -1, NULL, 0, NULL, &lost);
    if (lost) GetShortPathNameW(dir, dir, MAX_PATH);            /* Java 8 cannot find itself in a folder with letters of another language */
    SetCurrentDirectoryW(dir);

    HANDLE come = CreateEventW(NULL, FALSE, FALSE, L"Local\\Mira-Come"), bye = CreateEventW(NULL, FALSE, FALSE, L"Local\\Mira-Quit");
    HANDLE one = CreateMutexW(NULL, FALSE, L"Local\\Mira-Running");
    DWORD got = WaitForSingleObject(one, 0);
    if (got == WAIT_TIMEOUT) {                                   /* she is here already */
        if (!quit && !updated) { SetEvent(come); return 0; }
        if (quit) SetEvent(bye);
        got = WaitForSingleObject(one, 15000);
        if (got == WAIT_TIMEOUT) return 2;
    }
    if (quit) return 0;                                          /* the mutex is free again as this process ends */
    ResetEvent(bye); ResetEvent(come);

    SetCurrentProcessExplicitAppUserModelID(L"Akihiro2004.Mira");
    HANDLE t = CreateThread(NULL, 4 << 20, run, NULL, STACK_SIZE_PARAM_IS_A_RESERVATION, NULL);
    WaitForSingleObject(t, INFINITE);
    DWORD code = 0; GetExitCodeThread(t, &code);
    return (int) code;
}
