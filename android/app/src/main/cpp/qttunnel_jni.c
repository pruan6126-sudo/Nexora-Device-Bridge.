#include <jni.h>
#include <stdint.h>

extern void* quick_tunnel_start(uint16_t port);
extern const char* quick_tunnel_url(void* ctx);
extern void quick_tunnel_stop(void* ctx);

JNIEXPORT jlong JNICALL
Java_com_nexora_devicebridge_CloudflareTunnel_start(
    JNIEnv* env, jobject thiz, jint port) {
    if (port < 1 || port > 65535) return 0;
    return (jlong)(uintptr_t)quick_tunnel_start((uint16_t)port);
}

JNIEXPORT jstring JNICALL
Java_com_nexora_devicebridge_CloudflareTunnel_url(
    JNIEnv* env, jobject thiz, jlong ctx) {
    if (ctx == 0) return NULL;
    const char* value = quick_tunnel_url((void*)(uintptr_t)ctx);
    if (value == NULL) return NULL;
    return (*env)->NewStringUTF(env, value);
}

JNIEXPORT void JNICALL
Java_com_nexora_devicebridge_CloudflareTunnel_stop(
    JNIEnv* env, jobject thiz, jlong ctx) {
    if (ctx != 0) quick_tunnel_stop((void*)(uintptr_t)ctx);
}
