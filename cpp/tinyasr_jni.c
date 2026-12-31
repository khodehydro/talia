/*
 * talia — offline voice recorder & transcriber (Android)
 * JNI bridge to tinyasr (https://github.com/dkaraush/tinyasr, Apache License 2.0)
 */
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include "tinyasr.h"
#include "tinylid.h"

#define JNI_FN(name) Java_com_talia_voice_native_TaliaNative_##name

static void throw_ise(JNIEnv *env, const char *msg) {
    jclass c = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (c != NULL && !(*env)->ExceptionCheck(env)) (*env)->ThrowNew(env, c, msg);
}

static void throw_iae(JNIEnv *env, const char *msg) {
    jclass c = (*env)->FindClass(env, "java/lang/IllegalArgumentException");
    if (c != NULL && !(*env)->ExceptionCheck(env)) (*env)->ThrowNew(env, c, msg);
}

static char *jstr_to_c(JNIEnv *env, jstring s) {
    if (s == NULL) return NULL;
    const char *utf = (*env)->GetStringUTFChars(env, s, NULL);
    if (utf == NULL) return NULL;
    char *out = strdup(utf);
    (*env)->ReleaseStringUTFChars(env, s, utf);
    return out;
}

static uint8_t *read_file(const char *path, size_t *len) {
    FILE *f = fopen(path, "rb");
    if (f == NULL) return NULL;
    if (fseek(f, 0, SEEK_END) != 0) { fclose(f); return NULL; }
    long sz = ftell(f);
    if (sz < 0) { fclose(f); return NULL; }
    rewind(f);
    uint8_t *buf = (uint8_t *) malloc((size_t) sz);
    if (buf == NULL) { fclose(f); return NULL; }
    size_t rd = fread(buf, 1, (size_t) sz, f);
    fclose(f);
    if (rd != (size_t) sz) { free(buf); return NULL; }
    *len = (size_t) sz;
    return buf;
}

/* ---------------- model ---------------- */

JNIEXPORT jint JNICALL JNI_FN(version)(JNIEnv *env, jobject thiz) {
    (void) env; (void) thiz;
    return (jint) tinyasr_version();
}

JNIEXPORT jlong JNICALL JNI_FN(loadModel)(JNIEnv *env, jobject thiz, jstring j_asr, jstring j_vad, jstring j_para) {
    (void) thiz;
    char *asr = jstr_to_c(env, j_asr);
    char *vad = jstr_to_c(env, j_vad);
    char *para = jstr_to_c(env, j_para);
    tinyasr_models *m = NULL;
    if (asr == NULL || vad == NULL) {
        throw_iae(env, "missing model path");
    } else {
        char err[512] = {0};
        m = tinyasr_load_file(asr, vad, err, sizeof err);
        if (m == NULL) {
            throw_ise(env, err[0] ? err : "tinyasr_load_file failed");
        } else if (para != NULL && tinyasr_set_para_file(m, para, err, sizeof err) != 1) {
            tinyasr_free(m);
            m = NULL;
            throw_ise(env, err[0] ? err : "tinyasr_set_para_file failed");
        }
    }
    free(asr);
    free(vad);
    free(para);
    return (jlong) (intptr_t) m;
}

JNIEXPORT void JNICALL JNI_FN(freeModel)(JNIEnv *env, jobject thiz, jlong handle) {
    (void) env; (void) thiz;
    tinyasr_free((tinyasr_models *) (intptr_t) handle);
}

JNIEXPORT jint JNICALL JNI_FN(langCount)(JNIEnv *env, jobject thiz, jlong handle) {
    (void) env; (void) thiz;
    return (jint) tinyasr_lang_count((const tinyasr_models *) (intptr_t) handle);
}

JNIEXPORT jstring JNICALL JNI_FN(lang)(JNIEnv *env, jobject thiz, jlong handle, jint index) {
    (void) thiz;
    const char *l = tinyasr_lang((const tinyasr_models *) (intptr_t) handle, (uint32_t) index);
    return l ? (*env)->NewStringUTF(env, l) : NULL;
}

JNIEXPORT void JNICALL JNI_FN(setThreads)(JNIEnv *env, jobject thiz, jlong handle, jint threads) {
    (void) env; (void) thiz;
    tinyasr_set_threads((tinyasr_models *) (intptr_t) handle, (uint32_t) (threads > 0 ? threads : 1));
}

/* ---------------- live session ---------------- */

JNIEXPORT jlong JNICALL JNI_FN(sessionNew)(JNIEnv *env, jobject thiz, jlong model, jstring j_lang, jint beam, jboolean low_cpu) {
    (void) thiz;
    char *lang = jstr_to_c(env, j_lang);
    char err[512] = {0};
    tinyasr_session *s = tinyasr_session_new((const tinyasr_models *) (intptr_t) model,
                                             lang ? lang : "", NULL /* clock: library default */,
                                             (uint32_t) beam, low_cpu ? 1 : 0, err, sizeof err);
    free(lang);
    if (s == NULL) {
        throw_ise(env, err[0] ? err : "tinyasr_session_new failed");
        return 0;
    }
    return (jlong) (intptr_t) s;
}

JNIEXPORT jstring JNICALL JNI_FN(sessionPush)(JNIEnv *env, jobject thiz, jlong session, jfloatArray pcm) {
    (void) thiz;
    jsize n = (*env)->GetArrayLength(env, pcm);
    jfloat *f = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (f == NULL) return NULL;
    const char *res = tinyasr_session_push((tinyasr_session *) (intptr_t) session, f, (size_t) n);
    (*env)->ReleaseFloatArrayElements(env, pcm, f, JNI_ABORT);
    return res ? (*env)->NewStringUTF(env, res) : NULL;
}

JNIEXPORT jstring JNICALL JNI_FN(sessionFinish)(JNIEnv *env, jobject thiz, jlong session) {
    (void) thiz;
    const char *res = tinyasr_session_finish((tinyasr_session *) (intptr_t) session);
    return res ? (*env)->NewStringUTF(env, res) : NULL;
}

JNIEXPORT jstring JNICALL JNI_FN(sessionLang)(JNIEnv *env, jobject thiz, jlong session) {
    (void) thiz;
    const char *res = tinyasr_session_lang((const tinyasr_session *) (intptr_t) session);
    return res ? (*env)->NewStringUTF(env, res) : NULL;
}

JNIEXPORT void JNICALL JNI_FN(sessionFree)(JNIEnv *env, jobject thiz, jlong session) {
    (void) env; (void) thiz;
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

/* ---------------- recorded file pass ---------------- */

JNIEXPORT jlong JNICALL JNI_FN(fileNew)(JNIEnv *env, jobject thiz, jlong model, jstring j_lang, jint beam) {
    (void) thiz;
    char *lang = jstr_to_c(env, j_lang);
    char err[512] = {0};
    tinyasr_file *f = tinyasr_file_new((const tinyasr_models *) (intptr_t) model,
                                       lang ? lang : "", (uint32_t) beam, err, sizeof err);
    free(lang);
    if (f == NULL) {
        throw_ise(env, err[0] ? err : "tinyasr_file_new failed");
        return 0;
    }
    return (jlong) (intptr_t) f;
}

JNIEXPORT void JNICALL JNI_FN(filePush)(JNIEnv *env, jobject thiz, jlong file, jfloatArray pcm) {
    (void) thiz;
    jsize n = (*env)->GetArrayLength(env, pcm);
    jfloat *f = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (f == NULL) return;
    tinyasr_file_push((tinyasr_file *) (intptr_t) file, f, (size_t) n);
    (*env)->ReleaseFloatArrayElements(env, pcm, f, JNI_ABORT);
}

JNIEXPORT void JNICALL JNI_FN(fileFinish)(JNIEnv *env, jobject thiz, jlong file) {
    (void) env; (void) thiz;
    tinyasr_file_finish((tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jstring JNICALL JNI_FN(fileNext)(JNIEnv *env, jobject thiz, jlong file) {
    (void) thiz;
    const char *res = tinyasr_file_next((tinyasr_file *) (intptr_t) file);
    return res ? (*env)->NewStringUTF(env, res) : NULL;
}

JNIEXPORT jfloat JNICALL JNI_FN(fileProgress)(JNIEnv *env, jobject thiz, jlong file) {
    (void) env; (void) thiz;
    return tinyasr_file_progress((const tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jfloat JNICALL JNI_FN(filePosition)(JNIEnv *env, jobject thiz, jlong file) {
    (void) env; (void) thiz;
    return tinyasr_file_position((const tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jstring JNICALL JNI_FN(fileLang)(JNIEnv *env, jobject thiz, jlong file) {
    (void) thiz;
    const char *res = tinyasr_file_lang((const tinyasr_file *) (intptr_t) file);
    return res ? (*env)->NewStringUTF(env, res) : NULL;
}

JNIEXPORT void JNICALL JNI_FN(fileFree)(JNIEnv *env, jobject thiz, jlong file) {
    (void) env; (void) thiz;
    tinyasr_file_free((tinyasr_file *) (intptr_t) file);
}

/* ---------------- spoken language identification (tinylid) ---------------- */

JNIEXPORT jlong JNICALL JNI_FN(lidLoad)(JNIEnv *env, jobject thiz, jstring j_path) {
    (void) thiz;
    char *path = jstr_to_c(env, j_path);
    if (path == NULL) { throw_iae(env, "missing tinylid path"); return 0; }
    size_t len = 0;
    uint8_t *buf = read_file(path, &len);
    free(path);
    if (buf == NULL) { throw_ise(env, "cannot read tinylid model file"); return 0; }
    TinylidModel *m = tinylid_load(buf, len);
    free(buf);
    if (m == NULL) { throw_ise(env, "invalid tinylid model file"); return 0; }
    return (jlong) (intptr_t) m;
}

JNIEXPORT void JNICALL JNI_FN(lidFree)(JNIEnv *env, jobject thiz, jlong handle) {
    (void) env; (void) thiz;
    tinylid_free((TinylidModel *) (intptr_t) handle);
}

JNIEXPORT void JNICALL JNI_FN(lidSetVad)(JNIEnv *env, jobject thiz, jlong handle, jstring j_path) {
    (void) thiz;
    char *path = jstr_to_c(env, j_path);
    if (path == NULL) { throw_iae(env, "missing vad path"); return; }
    size_t len = 0;
    uint8_t *buf = read_file(path, &len);
    free(path);
    if (buf == NULL) { throw_ise(env, "cannot read silero_vad file"); return; }
    int32_t rc = tinylid_set_vad((TinylidModel *) (intptr_t) handle, buf, len);
    free(buf);
    if (rc != 0) throw_ise(env, "invalid silero_vad file for tinylid");
}

/* Returns a JSON string {"lang":"fa","p":0.93} when speech was detected, else NULL. */
JNIEXPORT jstring JNICALL JNI_FN(lidDetect)(JNIEnv *env, jobject thiz, jlong handle, jfloatArray pcm, jstring j_candidates) {
    (void) thiz;
    char *candidates = jstr_to_c(env, j_candidates);
    jsize n = (*env)->GetArrayLength(env, pcm);
    jfloat *f = (*env)->GetFloatArrayElements(env, pcm, NULL);
    jstring out = NULL;
    if (f != NULL) {
        char lang[32] = {0};
        float p = 0.0f;
        int32_t r = tinylid_detect((const TinylidModel *) (intptr_t) handle, f, (size_t) n,
                                  candidates, lang, sizeof lang, &p);
        (*env)->ReleaseFloatArrayElements(env, pcm, f, JNI_ABORT);
        if (r == 1) {
            char buf[96];
            snprintf(buf, sizeof buf, "{\"lang\":\"%s\",\"p\":%.4f}", lang, (double) p);
            out = (*env)->NewStringUTF(env, buf);
        }
    }
    free(candidates);
    return out;
}
