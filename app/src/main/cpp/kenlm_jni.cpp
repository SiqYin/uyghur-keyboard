#include <jni.h>
#include <android/log.h>
#include <exception>
#include <mutex>
#include <string>
#include <vector>

#include "lm/model.hh"             // lm::ngram::LoadVirtual, Config
#include "lm/state.hh"             // lm::ngram::State
#include "lm/virtual_interface.hh"  // base::Model, base::Vocabulary
#include "lm/return.hh"            // FullScoreReturn (prob = log10)
#include "lm/word_index.hh"        // WordIndex

namespace {
std::mutex g_model_mutex;
lm::base::Model *g_model = nullptr;
constexpr const char *kTag = "KenLM";
}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeInit(JNIEnv *env, jobject, jstring jpath) {
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    if (path == nullptr) return JNI_FALSE;
    bool ok = false;
    {
        std::lock_guard<std::mutex> lock(g_model_mutex);
        if (g_model != nullptr) {
            ok = true;
        } else {
            try {
                lm::ngram::Config config;
                g_model = lm::ngram::LoadVirtual(path, config);
                ok = (g_model != nullptr);
            } catch (const std::exception &e) {
                __android_log_print(ANDROID_LOG_ERROR, kTag, "load failed: %s", e.what());
                g_model = nullptr;
            } catch (...) {
                __android_log_print(ANDROID_LOG_ERROR, kTag, "load failed: unknown");
                g_model = nullptr;
            }
        }
    }
    env->ReleaseStringUTFChars(jpath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeScore(JNIEnv *env, jobject, jstring jword) {
    const char *word = env->GetStringUTFChars(jword, nullptr);
    if (word == nullptr) return -99.0f;
    float prob = -99.0f;
    {
        std::lock_guard<std::mutex> lock(g_model_mutex);
        if (g_model != nullptr) {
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
        }
    }
    env->ReleaseStringUTFChars(jword, word);
    return static_cast<jfloat>(prob);
}

namespace {
void splitWords(const std::string &s, std::vector<std::string> &out) {
    size_t i = 0;
    while (i < s.size()) {
        size_t j = s.find(' ', i);
        if (j == std::string::npos) { out.push_back(s.substr(i)); break; }
        if (j > i) out.push_back(s.substr(i, j - i));
        i = j + 1;
    }
}
void splitLines(const std::string &s, std::vector<std::string> &out) {
    size_t i = 0;
    while (i < s.size()) {
        size_t j = s.find('\n', i);
        if (j == std::string::npos) { out.push_back(s.substr(i)); break; }
        out.push_back(s.substr(i, j - i));
        i = j + 1;
    }
}
}  // namespace

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativePredict(JNIEnv *env, jobject, jstring jcontext, jstring jcands) {
    const char *ctx = env->GetStringUTFChars(jcontext, nullptr);
    const char *cds = env->GetStringUTFChars(jcands, nullptr);
    if (ctx == nullptr || cds == nullptr) {
        if (ctx) env->ReleaseStringUTFChars(jcontext, ctx);
        if (cds) env->ReleaseStringUTFChars(jcands, cds);
        return env->NewFloatArray(0);
    }
    std::vector<std::string> contextWords;
    std::vector<std::string> candidates;
    splitWords(ctx, contextWords);
    splitLines(cds, candidates);
    env->ReleaseStringUTFChars(jcontext, ctx);
    env->ReleaseStringUTFChars(jcands, cds);

    std::vector<jfloat> res;
    {
        std::lock_guard<std::mutex> lock(g_model_mutex);
        if (g_model != nullptr) {
            try {
                lm::ngram::State state;
                lm::ngram::State out;
                g_model->BeginSentenceWrite(&state);
                for (const auto &w : contextWords) {
                    lm::WordIndex idx = g_model->BaseVocabulary().Index(w.c_str());
                    lm::FullScoreReturn r = g_model->BaseFullScore(&state, idx, &out);
                    state = out;
                    (void)r;
                }
                res.reserve(candidates.size());
                for (const auto &c : candidates) {
                    lm::WordIndex idx = g_model->BaseVocabulary().Index(c.c_str());
                    lm::FullScoreReturn r = g_model->BaseFullScore(&state, idx, &out);
                    res.push_back(static_cast<jfloat>(r.prob));
                }
            } catch (...) {
                res.clear();
            }
        }
    }
    jfloatArray arr = env->NewFloatArray(static_cast<jsize>(res.size()));
    if (arr != nullptr && !res.empty()) {
        env->SetFloatArrayRegion(arr, 0, static_cast<jsize>(res.size()), res.data());
    }
    return arr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_siqyin_uyghurkeyboard_engine_KenLmScorer_nativeRelease(JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_model_mutex);
    delete g_model;
    g_model = nullptr;
}