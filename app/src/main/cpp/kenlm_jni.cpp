#include <jni.h>
#include <android/log.h>
#include <exception>
#include <string>

#include "lm/model.hh"             // lm::ngram::LoadVirtual, Config
#include "lm/state.hh"             // lm::ngram::State
#include "lm/virtual_interface.hh"  // base::Model, base::Vocabulary
#include "lm/return.hh"            // FullScoreReturn (prob = log10)
#include "lm/word_index.hh"        // WordIndex

namespace {
lm::ngram::base::Model *g_model = nullptr;
constexpr const char *kTag = "KenLM";
}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeInit(JNIEnv *env, jobject, jstring jpath) {
    if (g_model != nullptr) return JNI_TRUE;
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    if (path == nullptr) return JNI_FALSE;
    try {
        lm::ngram::Config config;
        g_model = lm::ngram::LoadVirtual(path, config);
    } catch (const std::exception &e) {
        __android_log_print(ANDROID_LOG_ERROR, kTag, "load failed: %s", e.what());
        g_model = nullptr;
    } catch (...) {
        __android_log_print(ANDROID_LOG_ERROR, kTag, "load failed: unknown");
        g_model = nullptr;
    }
    env->ReleaseStringUTFChars(jpath, path);
    return g_model != nullptr ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeScore(JNIEnv *env, jobject, jstring jword) {
    if (g_model == nullptr) return -99.0f;
    const char *word = env->GetStringUTFChars(jword, nullptr);
    if (word == nullptr) return -99.0f;
    float prob = -99.0f;
    try {
        lm::WordIndex idx = g_model->BaseVocabulary().Index(word);
        lm::ngram::State in_state;
        lm::ngram::State out_state;
        g_model->BeginSentenceWrite(&in_state);
        lm::FullScoreReturn ret = g_model->BaseFullScore(&in_state, idx, &out_state);
        prob = ret.prob;
    } catch (...) {
        prob = -99.0f;
    }
    env->ReleaseStringUTFChars(jword, word);
    return static_cast<jfloat>(prob);
}

extern "C" JNIEXPORT void JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeRelease(JNIEnv *, jobject) {
    delete g_model;
    g_model = nullptr;
}