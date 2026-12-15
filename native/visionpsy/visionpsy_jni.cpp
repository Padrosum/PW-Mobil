#include <jni.h>
#include <android/log.h>

#include "ggml-backend.h"
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#include <chrono>
#include <cstring>
#include <functional>
#include <mutex>
#include <pthread.h>
#include <sstream>
#include <string>
#include <vector>

#define LOG_TAG "VisionPsyJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct VisionPsyState {
    std::mutex mtx;
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    mtmd_context * mctx = nullptr;
    std::string model_name;
    std::string model_path;
    std::string mmproj_path;
    int threads = 6;
    bool using_gpu = false;
    bool backend_inited = false;

    void unload_locked() {
        if (mctx) {
            mtmd_free(mctx);
            mctx = nullptr;
        }
        if (ctx) {
            llama_free(ctx);
            ctx = nullptr;
        }
        if (model) {
            llama_model_free(model);
            model = nullptr;
        }
        model_name.clear();
    }
};

VisionPsyState g_state;

std::string json_escape(const std::string & s) {
    std::ostringstream o;
    for (unsigned char c : s) {
        switch (c) {
            case '"':  o << "\\\""; break;
            case '\\': o << "\\\\"; break;
            case '\b': o << "\\b"; break;
            case '\f': o << "\\f"; break;
            case '\n': o << "\\n"; break;
            case '\r': o << "\\r"; break;
            case '\t': o << "\\t"; break;
            default:
                if (c < 0x20) {
                    o << ' ';
                } else {
                    o << static_cast<char>(c);
                }
        }
    }
    return o.str();
}

std::string make_error_json(const std::string & msg) {
    return "{\"error\":\"" + json_escape(msg) + "\"}";
}

std::string jstring_to_std(JNIEnv * env, jstring js) {
    if (!js) return "";
    const char * chars = env->GetStringUTFChars(js, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(js, chars);
    return out;
}

// Extracts the first balanced JSON object `{...}` if the model wraps output in markdown fences.
std::string extract_json_object(const std::string & raw) {
    size_t start = raw.find('{');
    if (start == std::string::npos) return "";
    int depth = 0;
    bool in_str = false;
    bool esc = false;
    for (size_t i = start; i < raw.size(); ++i) {
        char c = raw[i];
        if (esc) {
            esc = false;
            continue;
        }
        if (c == '\\' && in_str) {
            esc = true;
            continue;
        }
        if (c == '"') {
            in_str = !in_str;
            continue;
        }
        if (!in_str) {
            if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return raw.substr(start, i - start + 1);
                }
            }
        }
    }
    return "";
}

// GBNF grammar guaranteeing 100% valid structured JSON matching Padros' Watcher schema
// while allowing full UTF-8 (including Turkish characters) inside string literals.
static const char * kVisionJsonGbnf = R"GBNF(
root      ::= "{" ws "\"scene\"" ws ":" ws string "," ws "\"objects\"" ws ":" ws obj-list "," ws "\"text\"" ws ":" ws text-list "," ws "\"relations\"" ws ":" ws rel-list ws "}"
obj-list  ::= "[" ws (obj-item (ws "," ws obj-item)*)? ws "]"
obj-item  ::= "{" ws "\"name\"" ws ":" ws string "," ws "\"score\"" ws ":" ws score ws "}"
text-list ::= "[" ws (text-item (ws "," ws text-item)*)? ws "]"
text-item ::= "{" ws "\"line\"" ws ":" ws string ws "}"
rel-list  ::= "[" ws (rel-item (ws "," ws rel-item)*)? ws "]"
rel-item  ::= "{" ws "\"subject\"" ws ":" ws string "," ws "\"relation\"" ws ":" ws string "," ws "\"object\"" ws ":" ws string ws "}"
score     ::= "0." [0-9] [0-9]? | "1.0" | "1"
string    ::= "\"" ([^"\\\x7F\x00-\x1F] | "\\" (["\\/bfnrt] | "u" [0-9a-fA-F]{4}))* "\""
ws        ::= [ \t\n]{0,4}
)GBNF";

// Runs heavy llama.cpp / shaderc / mtmd work on a dedicated 8 MB stack pthread
// to avoid Android's 1 MB Dispatchers.IO JVM worker thread stack overflow.
std::string run_on_large_stack(std::function<std::string()> fn) {
    struct Task {
        std::function<std::string()> fn;
        std::string result;
    } task{ std::move(fn), "" };

    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr, 8 * 1024 * 1024);

    pthread_t th;
    auto entry = [](void * arg) -> void * {
        auto * t = static_cast<Task *>(arg);
        try {
            t->result = t->fn();
        } catch (const std::exception & e) {
            t->result = make_error_json(std::string("Native istisna: ") + e.what());
        } catch (...) {
            t->result = make_error_json("Bilinmeyen native istisna");
        }
        return nullptr;
    };

    if (pthread_create(&th, &attr, entry, &task) == 0) {
        pthread_join(th, nullptr);
        pthread_attr_destroy(&attr);
        return task.result;
    }
    pthread_attr_destroy(&attr);
    return task.fn();
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_padros_miragelens_nativebridge_VisionPsyBridge_nativeInit(
    JNIEnv * env,
    jobject /* thiz */,
    jstring jModelPath,
    jstring jMmprojPath,
    jstring jModelName,
    jint threads,
    jboolean jUseGpu
) {
    const std::string model_path = jstring_to_std(env, jModelPath);
    const std::string mmproj_path = jstring_to_std(env, jMmprojPath);
    const std::string model_name = jstring_to_std(env, jModelName);
    const int n_threads = (threads < 1) ? 4 : (threads > 8 ? 8 : threads);
    const bool want_gpu = (jUseGpu == JNI_TRUE);

    std::string out = run_on_large_stack([&]() -> std::string {
    std::lock_guard<std::mutex> lock(g_state.mtx);

    g_state.unload_locked();

    if (!g_state.backend_inited) {
        llama_backend_init();
        g_state.backend_inited = true;
    }

    auto try_load = [&](bool use_gpu) -> std::string {
        g_state.unload_locked();

        static ggml_backend_dev_t cpu_only_devs[2] = { nullptr, nullptr };
        llama_model_params mparams = llama_model_default_params();
        if (!use_gpu) {
            // Strictly isolate CPU backend so Vulkan queue is never touched
            ggml_backend_dev_t cpu_dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
            if (cpu_dev) {
                cpu_only_devs[0] = cpu_dev;
                cpu_only_devs[1] = nullptr;
                mparams.devices = cpu_only_devs;
            }
            mparams.n_gpu_layers = 0;
        } else {
            mparams.n_gpu_layers = 99;
        }

        try {
            g_state.model = llama_model_load_from_file(model_path.c_str(), mparams);
        } catch (const std::exception & e) {
            return std::string("GGUF model yükleme istisnası: ") + e.what();
        }
        if (!g_state.model) {
            return "GGUF model yüklenemedi: " + model_path;
        }

        llama_context_params cparams = llama_context_default_params();
        cparams.n_ctx = 4096;
        // Smaller batch on Adreno Vulkan avoids VK_ERROR_DEVICE_LOST watchdog resets
        cparams.n_batch = use_gpu ? 128 : 512;
        cparams.n_ubatch = use_gpu ? 64 : 256;
        cparams.n_threads = n_threads;
        cparams.n_threads_batch = n_threads;

        try {
            g_state.ctx = llama_init_from_model(g_state.model, cparams);
        } catch (const std::exception & e) {
            g_state.unload_locked();
            return std::string("llama_context istisnası: ") + e.what();
        }
        if (!g_state.ctx) {
            g_state.unload_locked();
            return "llama_context oluşturulamadı";
        }

        mtmd_context_params mtmd_params = mtmd_context_params_default();
        // Keep vision encoder on CPU (fast on S25 Oryon, prevents Adreno ViT Vulkan DeviceLost)
        mtmd_params.use_gpu = false;
        mtmd_params.n_threads = n_threads;
        mtmd_params.warmup = false;

        try {
            g_state.mctx = mtmd_init_from_file(mmproj_path.c_str(), g_state.model, mtmd_params);
        } catch (const std::exception & e) {
            g_state.unload_locked();
            return std::string("mmproj istisnası: ") + e.what();
        }
        if (!g_state.mctx) {
            g_state.unload_locked();
            return "mmproj vision projector yüklenemedi";
        }
        return "";
    };

    bool active_gpu = want_gpu;
    std::string err = try_load(want_gpu);
    if (!err.empty() && want_gpu) {
        LOGE("Vulkan GPU init failed (%s), falling back to CPU", err.c_str());
        active_gpu = false;
        err = try_load(false);
    }
    if (!err.empty()) {
        LOGE("Failed to load model: %s", err.c_str());
        return make_error_json(err);
    }

    g_state.threads = n_threads;
    g_state.model_name = model_name.empty() ? "VisionPsy2" : model_name;
    g_state.model_path = model_path;
    g_state.mmproj_path = mmproj_path;
    g_state.using_gpu = active_gpu;
    LOGI("Loaded %s successfully (%d threads, gpu=%d)", g_state.model_name.c_str(), n_threads, active_gpu ? 1 : 0);

    return "{\"ok\":true,\"model\":\"" + json_escape(g_state.model_name) +
           "\",\"threads\":" + std::to_string(n_threads) +
           ",\"gpu\":" + std::string(active_gpu ? "true" : "false") + "}";
    });
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT void JNICALL
Java_com_padros_miragelens_nativebridge_VisionPsyBridge_nativeUnload(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    g_state.unload_locked();
}

JNIEXPORT jboolean JNICALL
Java_com_padros_miragelens_nativebridge_VisionPsyBridge_nativeIsLoaded(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_state.mtx);
    return (g_state.model && g_state.ctx && g_state.mctx) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_padros_miragelens_nativebridge_VisionPsyBridge_nativeDescribeImage(
    JNIEnv * env,
    jobject /* thiz */,
    jbyteArray jImageBytes,
    jstring jUserPrompt,
    jint maxTokens
) {
    const jsize len = env->GetArrayLength(jImageBytes);
    if (len <= 0) {
        return env->NewStringUTF(make_error_json("Boş görüntü verisi").c_str());
    }
    std::vector<unsigned char> img_buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(jImageBytes, 0, len, reinterpret_cast<jbyte *>(img_buf.data()));
    const std::string extra_prompt = jstring_to_std(env, jUserPrompt);

    std::string result_json = run_on_large_stack([&]() -> std::string {
    std::lock_guard<std::mutex> lock(g_state.mtx);

    if (!g_state.model || !g_state.ctx || !g_state.mctx) {
        return make_error_json("VisionPsy2 modeli yüklü değil");
    }

    const auto t0 = std::chrono::steady_clock::now();

    const char * marker = mtmd_default_marker();
    const bool is_smolvlm = (g_state.model_name.find("SmolVLM") != std::string::npos) ||
                            (g_state.model_name.find("smolvlm") != std::string::npos);

    const std::string task_instruction = extra_prompt.empty()
        ? "Identify all visible objects, read any visible text, and describe the scene in JSON."
        : extra_prompt;

    std::ostringstream prompt_ss;
    if (is_smolvlm) {
        // SmolVLM2 native Idefics3 chat template
        prompt_ss << "<|im_start|>User:"
                  << marker
                  << "You are a precise on-device vision analyzer. Output ONLY a single valid JSON object with no markdown fences:\n"
                  << "{\"scene\":\"<concise description>\",\"objects\":[{\"name\":\"<label>\",\"score\":0.92}],\"text\":[{\"line\":\"<visible text>\"}],\"relations\":[{\"subject\":\"<a>\",\"relation\":\"<rel>\",\"object\":\"<b>\"}]}\n"
                  << task_instruction
                  << "<end_of_utterance>\n"
                  << "Assistant:";
    } else {
        // Qwen / VisionPsy2 ChatML template
        prompt_ss << "<|im_start|>system\n"
                  << "You are a precise on-device vision analyzer. Output ONLY a single valid JSON object with no markdown fences and no extra text:\n"
                  << "{\"scene\":\"<concise description>\",\"objects\":[{\"name\":\"<label>\",\"score\":0.92}],\"text\":[{\"line\":\"<visible text>\"}],\"relations\":[{\"subject\":\"<a>\",\"relation\":\"<rel>\",\"object\":\"<b>\"}]}\n"
                  << "<|im_end|>\n"
                  << "<|im_start|>user\n"
                  << marker << "\n"
                  << task_instruction
                  << "<|im_end|>\n"
                  << "<|im_start|>assistant\n";
    }

    const std::string prompt_str = prompt_ss.str();

    mtmd_input_text inp_text;
    inp_text.text = prompt_str.c_str();
    inp_text.text_len = prompt_str.size();
    inp_text.add_special = true;
    inp_text.parse_special = true;

    auto run_eval = [&](llama_pos & out_past, int32_t & out_tok_rc, int32_t & out_eval_rc, size_t & out_n_tokens) -> bool {
        try {
            mtmd_helper_init_opt opt = mtmd_helper_init_opt_default();
            mtmd_helper_bitmap_wrapper bmp_wrap = mtmd_helper_bitmap_init_from_buf(
                g_state.mctx,
                img_buf.data(),
                img_buf.size(),
                false,
                opt
            );
            if (!bmp_wrap.bitmap) {
                out_tok_rc = -99;
                return false;
            }
            const mtmd_bitmap * bitmaps[1] = { bmp_wrap.bitmap };
            mtmd_input_chunks * chunks = mtmd_input_chunks_init();
            out_tok_rc = mtmd_tokenize(g_state.mctx, chunks, &inp_text, bitmaps, 1);
            mtmd_bitmap_free(bmp_wrap.bitmap);
            if (out_tok_rc != 0) {
                mtmd_input_chunks_free(chunks);
                return false;
            }
            out_n_tokens = mtmd_helper_get_n_tokens(chunks);
            llama_memory_clear(llama_get_memory(g_state.ctx), true);
            out_past = 0;
            const int32_t eval_batch = g_state.using_gpu ? 128 : 512;
            out_eval_rc = mtmd_helper_eval_chunks(
                g_state.mctx,
                g_state.ctx,
                chunks,
                0,
                0,
                eval_batch,
                true,
                &out_past
            );
            mtmd_input_chunks_free(chunks);
            return out_eval_rc == 0;
        } catch (const std::exception & e) {
            LOGE("run_eval exception: %s", e.what());
            out_eval_rc = -77;
            return false;
        }
    };

    llama_pos n_past = 0;
    int32_t tok_rc = 0;
    int32_t eval_rc = 0;
    size_t n_tokens = 0;
    bool eval_ok = run_eval(n_past, tok_rc, eval_rc, n_tokens);

    // If Vulkan GPU evaluation failed (e.g. VK_ERROR_DEVICE_LOST), reload strictly on CPU and retry once
    if (!eval_ok && g_state.using_gpu && !g_state.model_path.empty() && !g_state.mmproj_path.empty()) {
        LOGE("Vulkan eval failed (tok_rc=%d, eval_rc=%d, tokens=%zu); falling back strictly to CPU", tok_rc, eval_rc, n_tokens);
        g_state.unload_locked();
        static ggml_backend_dev_t cpu_only_devs_fb[2] = { nullptr, nullptr };
        llama_model_params mparams = llama_model_default_params();
        ggml_backend_dev_t cpu_dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_CPU);
        if (cpu_dev) {
            cpu_only_devs_fb[0] = cpu_dev;
            cpu_only_devs_fb[1] = nullptr;
            mparams.devices = cpu_only_devs_fb;
        }
        mparams.n_gpu_layers = 0;
        g_state.model = llama_model_load_from_file(g_state.model_path.c_str(), mparams);
        if (g_state.model) {
            llama_context_params cparams = llama_context_default_params();
            cparams.n_ctx = 4096;
            cparams.n_batch = 512;
            cparams.n_ubatch = 256;
            cparams.n_threads = g_state.threads;
            cparams.n_threads_batch = g_state.threads;
            g_state.ctx = llama_init_from_model(g_state.model, cparams);
        }
        if (g_state.ctx) {
            mtmd_context_params mtmd_params = mtmd_context_params_default();
            mtmd_params.use_gpu = false;
            mtmd_params.n_threads = g_state.threads;
            mtmd_params.warmup = false;
            g_state.mctx = mtmd_init_from_file(g_state.mmproj_path.c_str(), g_state.model, mtmd_params);
        }
        g_state.using_gpu = false;
        if (g_state.model && g_state.ctx && g_state.mctx) {
            eval_ok = run_eval(n_past, tok_rc, eval_rc, n_tokens);
        }
    }

    if (!eval_ok) {
        if (tok_rc == -99) {
            return make_error_json("Görüntü mtmd tarafından çözülemedi");
        }
        if (tok_rc != 0) {
            return make_error_json("mtmd_tokenize başarısız oldu (kod=" + std::to_string(tok_rc) + ")");
        }
        return make_error_json(
            "Görüntü/metin değerlendirmesi başarısız (rc=" + std::to_string(eval_rc) +
            ", tokens=" + std::to_string(n_tokens) + ", gpu=" + std::string(g_state.using_gpu ? "1" : "0") + ")"
        );
    }

    const llama_vocab * vocab = llama_model_get_vocab(g_state.model);
    llama_sampler * smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    bool grammar_active = false;
    llama_sampler * grammar_smpl = llama_sampler_init_grammar(vocab, kVisionJsonGbnf, "root");
    if (grammar_smpl) {
        llama_sampler_chain_add(smpl, grammar_smpl);
        grammar_active = true;
    } else {
        LOGE("GBNF grammar init failed; continuing without grammar constraint");
    }
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(0.15f));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(42));

    const int n_predict = (maxTokens < 64) ? 256 : (maxTokens > 768 ? 768 : maxTokens);
    std::string generated;
    generated.reserve(1024);

    llama_batch batch = llama_batch_init(1, 0, 1);

    for (int i = 0; i < n_predict; ++i) {
        llama_token token = llama_sampler_sample(smpl, g_state.ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) {
            break;
        }
        char piece[256];
        int n = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (n > 0) {
            generated.append(piece, static_cast<size_t>(n));
        }

        // Early stop once a complete balanced JSON object has been emitted
        if (generated.find('{') != std::string::npos && !extract_json_object(generated).empty()) {
            break;
        }

        batch.n_tokens = 1;
        batch.token[0] = token;
        batch.pos[0] = n_past++;
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = true;

        if (llama_decode(g_state.ctx, batch) != 0) {
            break;
        }
    }

    llama_batch_free(batch);
    llama_sampler_free(smpl);

    const auto elapsed_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - t0
    ).count();

    std::string json_obj = extract_json_object(generated);
    std::string final_json;
    if (!json_obj.empty()) {
        // Inject meta block before the final closing brace
        std::string meta = ",\"meta\":{\"model\":\"" + json_escape(g_state.model_name) +
                           "\",\"engine\":\"llama.cpp-mtmd\",\"grammar\":\"" +
                           std::string(grammar_active ? "gbnf" : "none") +
                           "\",\"inference_ms\":" +
                           std::to_string(elapsed_ms) + ",\"preprocess_ms\":0,\"total_ms\":" +
                           std::to_string(elapsed_ms) + ",\"threads\":" +
                           std::to_string(g_state.threads) + ",\"passes\":1}";
        final_json = json_obj.substr(0, json_obj.size() - 1) + meta + "}";
    } else {
        // Fallback: wrap free-text response into our standard schema so the UI always renders cleanly
        final_json = "{\"scene\":\"" + json_escape(generated) +
                     "\",\"object_count\":0,\"objects\":[],\"text\":[],\"relations\":[]," +
                     "\"meta\":{\"model\":\"" + json_escape(g_state.model_name) +
                     "\",\"engine\":\"llama.cpp-mtmd\",\"inference_ms\":" +
                     std::to_string(elapsed_ms) + ",\"preprocess_ms\":0,\"total_ms\":" +
                     std::to_string(elapsed_ms) + ",\"threads\":" +
                     std::to_string(g_state.threads) + ",\"passes\":1}}";
    }

    return final_json;
    });
    return env->NewStringUTF(result_json.c_str());
}

} // extern "C"
