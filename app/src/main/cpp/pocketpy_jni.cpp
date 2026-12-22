#include <jni.h>
#include <mutex>
#include <string>

#include "pocketpy.h"

namespace {

std::mutex g_mutex;
std::string g_output;
std::string g_input;
size_t g_input_pos = 0;

void pk_print(const char* text) {
    if (text) g_output += text;
}

void pk_flush() {}

int pk_getchr() {
    if (g_input_pos >= g_input.size()) return EOF;
    return static_cast<unsigned char>(g_input[g_input_pos++]);
}

std::string from_jstring(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

}  // namespace

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_qian_emooo_sim_PythonEngine_nativeRun(
    JNIEnv* env, jobject, jstring codeValue, jstring stdinValue, jint timeoutMs) {
    std::lock_guard<std::mutex> lock(g_mutex);

    std::string code = from_jstring(env, codeValue);
    std::string input = from_jstring(env, stdinValue);
    g_output.clear();
    g_input = std::move(input);
    g_input_pos = 0;

    static bool initialized = false;
    if (!initialized) {
        py_initialize();
        initialized = true;
    } else {
        py_resetvm();
    }

    py_callbacks()->print = pk_print;
    py_callbacks()->flush = pk_flush;
    py_callbacks()->getchr = pk_getchr;

    py_StackRef base = py_peek(0);
    py_watchdog_begin(timeoutMs > 0 ? timeoutMs : 2000);
    bool ok = py_exec(code.c_str(), "main.py", EXEC_MODE, nullptr);
    py_watchdog_end();

    std::string error;
    if (!ok) {
        char* message = py_formatexc();
        if (message) {
            error = message;
            py_free(message);
        } else {
            error = "Python 运行出错";
        }
        py_clearexc(base);
    }

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(2, stringClass, nullptr);
    jstring out = env->NewStringUTF(g_output.c_str());
    env->SetObjectArrayElement(result, 0, out);
    env->DeleteLocalRef(out);
    if (!error.empty()) {
        jstring err = env->NewStringUTF(error.c_str());
        env->SetObjectArrayElement(result, 1, err);
        env->DeleteLocalRef(err);
    }
    env->DeleteLocalRef(stringClass);
    return result;
}
