#include <llama.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <fstream>
#include <iostream>
#include <iterator>
#include <stdexcept>
#include <string>
#include <vector>

using Clock = std::chrono::steady_clock;
static double elapsed(Clock::time_point start) {
    return std::chrono::duration<double, std::milli>(Clock::now() - start).count();
}
static std::string read(const char *path) {
    std::ifstream stream(path, std::ios::binary);
    if (!stream) throw std::runtime_error("Cannot open input");
    return {std::istreambuf_iterator<char>(stream), {}};
}
static auto tokenize(const llama_vocab *vocab, const std::string &text) {
    std::vector<llama_token> result(text.size() + 32);
    auto size = llama_tokenize(vocab, text.data(), text.size(), result.data(), result.size(), false, true);
    if (size <= 0) throw std::runtime_error("Tokenization failed");
    result.resize(size);
    return result;
}
static void decode(llama_context *ctx, const std::vector<llama_token> &tokens, int from, int until) {
    for (int offset = from; offset < until;) {
        const int n = std::min(128, until - offset);
        auto batch = llama_batch_init(n, 0, 1);
        batch.n_tokens = n;
        for (int j = 0; j < n; j++) {
            batch.token[j] = tokens[offset + j];
            batch.pos[j] = offset + j;
            batch.n_seq_id[j] = 1;
            batch.seq_id[j][0] = 0;
            batch.logits[j] = j == n - 1;
        }
        const int result = llama_decode(ctx, batch);
        llama_batch_free(batch);
        if (result != 0) throw std::runtime_error("Decode failed");
        offset += n;
    }
}
int main(int argc, char **argv) {
    if (argc != 4) return 2;
    llama_log_set([](ggml_log_level, const char*, void*){}, nullptr);
    llama_backend_init();
    auto params = llama_model_default_params();
    params.n_gpu_layers = 0;
    auto model = llama_model_load_from_file(argv[1], params);
    if (!model) throw std::runtime_error("Model load failed");
    auto cfg = llama_context_default_params();
    cfg.n_ctx = 2048;
    cfg.n_batch = cfg.n_ubatch = 128;
    cfg.n_threads = cfg.n_threads_batch = 3;
    auto ctx = llama_init_from_model(model, cfg);
    if (!ctx) throw std::runtime_error("Context failed");
    const auto vocab = llama_model_get_vocab(model);
    const auto full = tokenize(vocab, read(argv[3]));
    const auto prefix = tokenize(vocab, read(argv[2]));
    const int common = std::distance(prefix.begin(), std::mismatch(prefix.begin(), prefix.end(), full.begin(), full.end()).first);
    if (common <= 0 || common >= static_cast<int>(full.size())) throw std::runtime_error("Expected fixed prefix plus a suffix");
    const auto mem = llama_get_memory(ctx);
    decode(ctx, full, 0, common);
    const auto size = llama_state_seq_get_size(ctx, 0);
    if (!size) throw std::runtime_error("No serializable state");
    std::vector<uint8_t> state(size);
    if (llama_state_seq_get_data(ctx, state.data(), state.size(), 0) != size)
        throw std::runtime_error("Incomplete state");
    const int count = llama_vocab_n_tokens(vocab);
    std::cout << "prefix_tokens=" << common << " total_tokens=" << full.size()
              << " checkpoint_bytes=" << state.size() << "\n";
    for (int i = 0; i < 3; ++i) {
        llama_memory_clear(mem, true);
        const auto baseline = Clock::now();
        decode(ctx, full, 0, full.size());
        const auto full_ms = elapsed(baseline);
        const auto *a = llama_get_logits_ith(ctx, -1);
        const std::vector<float> before(a, a + count);
        llama_memory_clear(mem, true);
        const auto restored = Clock::now();
        const auto filled = llama_state_seq_set_data(ctx, state.data(), state.size(), 0);
        if (filled != state.size()) throw std::runtime_error("Could not restore exact prefix");
        const double restore_ms = elapsed(restored);
        decode(ctx, full, common, full.size());
        const auto *after = llama_get_logits_ith(ctx, -1);
        float max_diff = 0.f;
        for (int j = 0; j < count; ++j) max_diff = std::max(max_diff, std::abs(after[j] - before[j]));
        const bool same_top = std::distance(before.begin(), std::max_element(before.begin(), before.end())) ==
                              std::distance(after, std::max_element(after, after + count));
        std::cout << "round=" << i << " cold_prefill_ms=" << full_ms
            << " restore_ms=" << restore_ms << " restored_prefill_ms=" << elapsed(restored)
            << " top_token_matches=" << same_top << " max_logit_delta=" << max_diff << "\n";
    }
    llama_free(ctx);
    llama_model_free(model);
}
