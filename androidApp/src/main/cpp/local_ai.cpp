#include <jni.h>
#include <llama.h>
#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
constexpr int kContext = 2048;
constexpr int kOutput = 128;
// The model can select source indexes but cannot write replacement evidence.
constexpr const char *kDraftGrammar = R"gbnf(
root ::= "{" ws "\"title\"" ws ":" ws "\"" title-char{1,64} "\"" ws "," ws "\"category\"" ws ":" ws category ws "," ws "\"highlights\"" ws ":" ws "[" ws index (ws "," ws index){0,3} ws "]" ws "}"
title-char ::= [^"\\\x00-\x1f]
category ::= "\"work\"" | "\"study\"" | "\"personal\"" | "\"reference\"" | "\"general\""
ws ::= [ \t\r\n]{0,8}
)gbnf";
std::once_flag backend;
void quiet(ggml_log_level, const char *, void *) {}

struct Decode {
    llama_batch batch;
    Decode() : batch(llama_batch_init(128, 0, 1)) {}
    ~Decode() { llama_batch_free(batch); }

    int run(llama_context *context, const llama_token *tokens, int count, int position) {
        batch.n_tokens = count;
        for (int i = 0; i < count; ++i) {
            batch.token[i] = tokens[i];
            batch.pos[i] = position + i;
            batch.n_seq_id[i] = 1;
            batch.seq_id[i][0] = 0;
            batch.logits[i] = i == count - 1;
        }
        return llama_decode(context, batch);
    }
};
}  // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_enfold_studio_LocalSummary_nativeSummarize(
    JNIEnv *env, jobject, jstring path, jbyteArray prompt, jobject cancelled,
    jint line_count, jobject model_ready
) {
    try {
        const jsize size = env->GetArrayLength(prompt);
        if (size == 0 || size > 8000 || line_count < 1 || line_count > 8 || !model_ready) return nullptr;
        const jclass cls = env->GetObjectClass(cancelled);
        if (cls == nullptr) return nullptr;
        const jmethodID check = env->GetMethodID(cls, "get", "()Z");
        if (check == nullptr) return nullptr;
        auto stop = [&]() { return env->CallBooleanMethod(cancelled, check) || env->ExceptionCheck(); };
        if (stop()) return nullptr;
        std::string input(size, '\0');
        env->GetByteArrayRegion(prompt, 0, size, reinterpret_cast<jbyte *>(input.data()));
        if (env->ExceptionCheck()) return nullptr;
        std::call_once(backend, [] { llama_log_set(quiet, nullptr); llama_backend_init(); });
        const char *location = env->GetStringUTFChars(path, nullptr);
        if (location == nullptr) return nullptr;
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        auto *raw = llama_model_load_from_file(location, params);
        env->ReleaseStringUTFChars(path, location);
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(raw, llama_model_free);
        if (!model || stop()) return nullptr;
        const auto *vocab = llama_model_get_vocab(model.get());
        std::vector<llama_token> tokens(kContext - kOutput);
        int count = llama_tokenize(vocab, input.data(), size, tokens.data(), tokens.size(), false, true);
        if (count <= 0) return nullptr;
        auto config = llama_context_default_params();
        config.n_ctx = kContext;
        config.n_batch = 128;
        config.n_ubatch = 128;
        config.n_threads = 3;
        config.n_threads_batch = 3;
        std::unique_ptr<llama_context, decltype(&llama_free)> context(
            llama_init_from_model(model.get(), config), llama_free);
        if (!context || stop()) return nullptr;
        const jclass ready_cls = env->GetObjectClass(model_ready);
        if (!ready_cls) return nullptr;
        const jmethodID run = env->GetMethodID(ready_cls, "run", "()V");
        if (!run) return nullptr;
        env->CallVoidMethod(model_ready, run);
        if (stop()) return nullptr;
        Decode batch;
        for (int offset = 0; offset < count;) {
            const int chunk = std::min(count - offset, 128);
            if (stop() || batch.run(context.get(), tokens.data() + offset, chunk, offset) != 0) return nullptr;
            offset += chunk;
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
            llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
        if (!sampler) return nullptr;
        const std::string index_rule = line_count == 1
            ? "index ::= \"1\"\n"
            : "index ::= [1-" + std::to_string(line_count) + "]\n";
        const auto grammar_text = std::string(kDraftGrammar) + index_rule;
        auto *grammar = llama_sampler_init_grammar(vocab, grammar_text.c_str(), "root");
        if (!grammar) return nullptr;
        llama_sampler_chain_add(sampler.get(), grammar);
        auto *greedy = llama_sampler_init_greedy();
        if (!greedy) return nullptr;
        llama_sampler_chain_add(sampler.get(), greedy);
        std::string output;
        for (int i = 0; i < kOutput; ++i) {
            if (stop()) return nullptr;
            const auto token = llama_sampler_sample(sampler.get(), context.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) break;
            char piece[512];
            const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            if (length < 0) return nullptr;
            output.append(piece, length);
            if (i + 1 < kOutput && batch.run(context.get(), &token, 1, count + i) != 0) return nullptr;
        }
        auto *result = env->NewByteArray(output.size());
        if (result != nullptr) env->SetByteArrayRegion(result, 0, output.size(),
            reinterpret_cast<const jbyte *>(output.data()));
        return result;
    } catch (...) {
        return nullptr;
    }
}
