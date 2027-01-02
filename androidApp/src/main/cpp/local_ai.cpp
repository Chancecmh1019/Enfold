#if !defined(__OPTIMIZE__)
#error "enfold_ai must be compiled with optimization"
#endif
#include "ggml_build_info.h"
#include <jni.h>
#include <llama.h>
#include <ggml-backend.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
constexpr int kContext = 2048;
constexpr int kLegacyOutput = 128;
constexpr int kStructuredOutput = 176;
constexpr int kCoverageOutput = 256;
using Clock = std::chrono::steady_clock;
// Numeric telemetry only. Keep the layout in sync with InferenceTiming.
struct NativeTiming {
    JNIEnv *env;
    jlongArray output;
    Clock::time_point start = Clock::now();
    jlong value[13] = {};
    NativeTiming(JNIEnv *env, jlongArray output) : env(env), output(output) {
#if defined(__OPTIMIZE__)
        value[0] = 1;
#endif
        value[2] = 3; // Decode threads; unchanged in the baseline.
        value[10] = 1; // Invalid input unless a later stage is reached.
    }
    ~NativeTiming() {
        value[9] = us(start);
        if (output && !env->ExceptionCheck() && env->GetArrayLength(output) == 13)
            env->SetLongArrayRegion(output, 0, 13, value);
    }
    static jlong us(Clock::time_point started) {
        return std::chrono::duration_cast<std::chrono::microseconds>(Clock::now() - started).count();
    }
};
bool deadline_reached(void *data) {
    return Clock::now() >= *static_cast<const Clock::time_point *>(data);
}
// The model can select source indexes but cannot write replacement evidence.
constexpr const char *kDraftGrammar = R"gbnf(
root ::= "{" ws "\"title\"" ws ":" ws "\"" title-char{1,64} "\"" ws "," ws "\"category\"" ws ":" ws category ws "," ws "\"highlights\"" ws ":" ws "[" ws index (ws "," ws index){0,3} ws "]" ws "}"
title-char ::= [^"\\\x00-\x1f]
category ::= "\"work\"" | "\"study\"" | "\"personal\"" | "\"reference\"" | "\"general\""
ws ::= [ \t\r\n]{0,8}
)gbnf";
constexpr const char *kStructuredGrammar = R"gbnf(
root ::= "{" ws "\"type\"" ws ":" ws (basic-type ws "," ws title ws "," ws "\"sections\"" ws ":" ws regular-list | prose-type ws "," ws title ws "," ws "\"sections\"" ws ":" ws prose-list) ws "}"
title ::= "\"title\"" ws ":" ws "\"" ch{1,24} "\""
basic-type ::= "\"event\"" | "\"receipt\"" | "\"notice\"" | "\"chat\"" | "\"other\""
prose-type ::= "\"article\"" | "\"note\""
regular-list ::= "[" ws (regular-section (ws "," ws regular-section){0,3})? ws "]"
prose-list ::= "[" ws (prose-section (ws "," ws prose-section){0,3})? ws "]"
regular-section ::= "{" ws "\"h\"" ws ":" ws head ws "," ws ids ws "}"
prose-section ::= "{" ws "\"h\"" ws ":" ws (head | "\"" ch{2,8} "\"") ws "," ws ids ws "}"
head ::= "\"time\"" | "\"place\"" | "\"todo\"" | "\"warning\"" | "\"cost\"" | "\"contact\"" | "\"key\"" | "\"other\""
ids ::= "\"ids\"" ws ":" ws "[" ws index (ws "," ws index){0,5} ws "]"
ch ::= [^"\\\x00-\x1f]
ws ::= [ \t\r\n]{0,8}
)gbnf";

// The complete-source parser accepts only app-defined headings and nonblank source IDs.
constexpr const char *kCoverageGrammar = R"gbnf(
root ::= "{\"type\":" type ",\"title\":\"" ch{1,24} "\",\"sections\":[" (section ("," section){0,3})? "]}"
type ::= "\"event\"" | "\"receipt\"" | "\"notice\"" | "\"chat\"" | "\"article\"" | "\"note\"" | "\"other\""
section ::= "{\"h\":" head ",\"ids\":[" index ("," index){0,5} "]}"
head ::= "\"time\"" | "\"place\"" | "\"todo\"" | "\"warning\"" | "\"cost\"" | "\"contact\"" | "\"key\"" | "\"other\""
ch ::= [^"\\\x00-\x1f]
)gbnf";

constexpr const char *kOverallTitleGrammar = R"gbnf(
root ::= "{\"title\":\"" ch{0,24} "\"}"
ch ::= [^"\\\x00-\x1f]
)gbnf";

std::string allowed_indices(int count, jint mask) {
    std::string result = "index ::= ";
    bool first = true;
    for (int index = 1; index <= count; ++index) {
        if (mask != 0 && !(mask & (1 << (index - 1)))) continue;
        if (!first) result += " | ";
        result += "\"" + std::to_string(index) + "\"";
        first = false;
    }
    return result + "\n";
}
std::once_flag backend;
void quiet(ggml_log_level, const char *, void *) {}
void init_cpu() {
    std::call_once(backend, [] { llama_log_set(quiet, nullptr); llama_backend_init(); });
}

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

extern "C" JNIEXPORT jstring JNICALL
Java_com_enfold_studio_LocalSummary_nativeBuildInfo(JNIEnv *env, jobject) {
    try {
        init_cpu();
        const auto info = std::string("ggml_cxx_flags=") + kGgmlBuildFlags +
            "\nllama_system_info=" + llama_print_system_info();
        return env->NewStringUTF(info.c_str());
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_enfold_studio_LocalSummary_nativeSummarize(
    JNIEnv *env, jobject, jstring path, jbyteArray prompt, jobject cancelled,
    jint line_count, jboolean structured, jboolean prepend_bos, jobject model_ready, jlong budget_ms, jlongArray timing_out, jint coverage_mask,
    jboolean title_only
) {
    NativeTiming timing(env, timing_out);
    try {
        const jsize size = env->GetArrayLength(prompt);
        const int output_limit = title_only ? 72 : coverage_mask ? kCoverageOutput : structured ? kStructuredOutput : kLegacyOutput;
        if (size == 0 || size > 8000 || !model_ready) return nullptr;
        if (title_only ? (line_count != 0 || coverage_mask || structured)
                       : (line_count < 1 || line_count > (structured ? 24 : 8))) return nullptr;
        if (coverage_mask && (!structured || coverage_mask < 0 || coverage_mask >> line_count)) return nullptr;
        const jclass cls = env->GetObjectClass(cancelled);
        if (cls == nullptr) return nullptr;
        const jmethodID check = env->GetMethodID(cls, "get", "()Z");
        if (check == nullptr) return nullptr;
        if (budget_ms <= 0) return nullptr;
        auto deadline = Clock::now() + std::chrono::milliseconds(budget_ms);
        auto stop = [&]() {
            if (deadline_reached(&deadline)) { timing.value[10] = 8; return true; }
            if (env->CallBooleanMethod(cancelled, check) || env->ExceptionCheck()) {
                timing.value[10] = 9;
                return true;
            }
            return false;
        };
        if (stop()) return nullptr;
        std::string input(size, '\0');
        env->GetByteArrayRegion(prompt, 0, size, reinterpret_cast<jbyte *>(input.data()));
        if (env->ExceptionCheck()) return nullptr;
        init_cpu();
        timing.value[1] = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU) != nullptr ? 1 : 0;
        timing.value[10] = 2;
        const char *location = env->GetStringUTFChars(path, nullptr);
        if (location == nullptr) return nullptr;
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        params.progress_callback = [](float, void *data) { return !deadline_reached(data); };
        params.progress_callback_user_data = &deadline;
        const auto loadStart = Clock::now();
        auto *raw = llama_model_load_from_file(location, params);
        timing.value[3] = NativeTiming::us(loadStart);
        env->ReleaseStringUTFChars(path, location);
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(raw, llama_model_free);
        if (stop() || !model) return nullptr;
        const auto *vocab = llama_model_get_vocab(model.get());
        std::vector<llama_token> tokens(kContext - output_limit);
        timing.value[10] = 3;
        const int prefix = prepend_bos ? 1 : 0;
        if (prefix) {
            const auto bos = llama_vocab_bos(vocab);
            if (bos < 0) return nullptr;
            tokens[0] = bos;
        }
        int count = llama_tokenize(vocab, input.data(), size, tokens.data() + prefix,
                                   tokens.size() - prefix, false, true);
        if (count <= 0) return nullptr;
        count += prefix;
        timing.value[4] = count;
        timing.value[10] = 4;
        auto config = llama_context_default_params();
        config.n_ctx = kContext;
        config.n_batch = 128;
        config.n_ubatch = 128;
        config.n_threads = 3;
        config.n_threads_batch = 3;
        config.abort_callback = deadline_reached;
        config.abort_callback_data = &deadline;
        const auto contextStart = Clock::now();
        std::unique_ptr<llama_context, decltype(&llama_free)> context(
            llama_init_from_model(model.get(), config), llama_free);
        timing.value[11] = NativeTiming::us(contextStart);
        if (stop() || !context) return nullptr;
        const jclass ready_cls = env->GetObjectClass(model_ready);
        if (!ready_cls) return nullptr;
        const jmethodID run = env->GetMethodID(ready_cls, "run", "()V");
        if (!run) return nullptr;
        env->CallVoidMethod(model_ready, run);
        if (stop()) return nullptr;
        Decode batch;
        timing.value[10] = 5;
        const auto prefillStart = Clock::now();
        for (int offset = 0; offset < count;) {
            const int chunk = std::min(count - offset, 128);
            const bool failed = stop() || batch.run(context.get(), tokens.data() + offset, chunk, offset) != 0;
            timing.value[5] = NativeTiming::us(prefillStart);
            if (failed) { stop(); return nullptr; }
            offset += chunk;
            timing.value[12] = offset;
        }
        timing.value[10] = 6;
        const auto grammar_text = title_only ? std::string(kOverallTitleGrammar)
            : std::string(coverage_mask ? kCoverageGrammar : structured ? kStructuredGrammar : kDraftGrammar)
                + allowed_indices(line_count, coverage_mask);
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> grammar(
            llama_sampler_init_grammar(vocab, grammar_text.c_str(), "root"), llama_sampler_free);
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> greedy(
            llama_sampler_init_greedy(), llama_sampler_free);
        const auto vocab_size = llama_vocab_n_tokens(vocab);
        if (!grammar || !greedy || vocab_size <= 0) return nullptr;
        std::vector<llama_token_data> fallback_candidates;
        auto sample = [&]() -> llama_token {
            const auto *logits = llama_get_logits_ith(context.get(), -1);
            if (!logits) return LLAMA_TOKEN_NULL;
            const auto *top = std::max_element(logits, logits + vocab_size);
            if (!std::isfinite(*top)) return LLAMA_TOKEN_NULL;
            const auto top_id = static_cast<llama_token>(top - logits);
            llama_token_data candidate{top_id, *top, 0.0f};
            llama_token_data_array first{&candidate, 1, -1, false};
            // If the unconstrained greedy winner already satisfies the grammar, then
            // filtering other vocabulary entries cannot change the winner.
            llama_sampler_apply(grammar.get(), &first);
            if (std::isfinite(candidate.logit)) return top_id;
            fallback_candidates.resize(vocab_size);
            for (llama_token id = 0; id < vocab_size; ++id)
                fallback_candidates[id] = {id, logits[id], 0.0f};
            llama_token_data_array all{fallback_candidates.data(), fallback_candidates.size(), -1, false};
            llama_sampler_apply(grammar.get(), &all);
            llama_sampler_apply(greedy.get(), &all);
            if (all.selected < 0 || static_cast<size_t>(all.selected) >= all.size ||
                !std::isfinite(all.data[all.selected].logit)) return LLAMA_TOKEN_NULL;
            return all.data[all.selected].id;
        };
        std::string output;
        bool inside_string = false;
        bool complete = false;
        int depth = 0;
        timing.value[10] = 7;
        auto firstToken = Clock::now();
        for (int i = 0; i < output_limit; ++i) {
            if (stop()) return nullptr;
            const auto token = sample();
            if (token == LLAMA_TOKEN_NULL) return nullptr;
            if (llama_vocab_is_eog(vocab, token)) break;
            llama_sampler_accept(grammar.get(), token);
            if (timing.value[7]++ == 0) {
                firstToken = Clock::now();
                timing.value[6] = NativeTiming::us(timing.start);
            }
            timing.value[8] = NativeTiming::us(firstToken);
            char piece[512];
            const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            if (length < 0) return nullptr;
            for (int j = 0; j < length; ++j) {
                const char next = piece[j];
                output.push_back(next);
                // The grammar disallows escapes. A brace inside a title does not end the object.
                if (next == '"') inside_string = !inside_string;
                if (!inside_string && next == '{') ++depth;
                if (!inside_string && next == '}' && --depth == 0) break;
            }
            if (!inside_string && depth == 0 && !output.empty() && output.back() == '}') {
                complete = true;
                break;
            }
            if (i + 1 < output_limit && batch.run(context.get(), &token, 1, count + i) != 0) {
                stop();
                return nullptr;
            }
        }
        if (!complete) {
            timing.value[10] = 10;
            return nullptr;
        }
        auto *result = env->NewByteArray(output.size());
        if (result != nullptr) env->SetByteArrayRegion(result, 0, output.size(),
            reinterpret_cast<const jbyte *>(output.data()));
        if (result && !env->ExceptionCheck()) timing.value[10] = 0;
        return result;
    } catch (...) {
        timing.value[10] = 7;
        return nullptr;
    }
}
