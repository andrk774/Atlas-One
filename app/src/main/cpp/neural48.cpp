// CPU inference for the bundled distilled M2M100 (NLLB) and Marian checkpoints.
// The APK owns the mmap. All tensor views, caches and workers die with the call.
#include <jni.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <condition_variable>
#include <cstdint>
#include <cstring>
#include <functional>
#include <map>
#include <mutex>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>
#if defined(__aarch64__)
#include <arm_neon.h>
#elif defined(__AVX2__) || defined(__SSSE3__)
#include <immintrin.h>
#endif

namespace {
using namespace std;
constexpr int depth=64;
constexpr int maxInput=128, maxOutput=256;
using Vec=vector<float>;
void require(bool valid) {
    if (!valid) throw invalid_argument("model");
}
struct Reader {
    const uint8_t *p;
    size_t left;
    const uint8_t* take(size_t n) {
        require(n<=left);
        auto data=p;
        left-=n; p+=n;
        return data;
    }
    uint32_t integer() {
        uint32_t n;
        memcpy(&n,take(4),4);
        return n;
    }
};
struct Tensor {
    int rows, cols;
    const float *values; // vectors are FP32. For matrices this holds the row scales.
    const int8_t *data;
};
struct Weights {
    map<string,Tensor> tensors;
    Weights(const void *base, jlong len) {
        require(base && uintptr_t(base)%4==0 && len>12 && len<700000000);
        Reader r{static_cast<const uint8_t*>(base), size_t(len)};
        require(memcmp(r.take(8),"ATLAS048",8)==0);
        auto count=r.integer();
        require(count>=253 && count<600);
        for (unsigned i=0;i<count;i++) {
            auto name=reinterpret_cast<const char*>(r.take(128));
            require(name[0] && !name[127]);
            uint32_t a=r.integer(),b=r.integer();
            require((a==1 || a==512 || a==1024 || a==2048 || a==4096 || a==256206 || a==64110 || a==64172 || a==57186 || a==43620 || a==58455 || a==62518 || a==69667)
                    && (b==512 || b==1024 || b==2048 || b==4096 || (a==1 && (b==64110 || b==64172 || b==57186 || b==43620 || b==58455 || b==62518 || b==69667))));
            auto scales=reinterpret_cast<const float*>(r.take((a==1 ? b : a)*4));
            auto data=a==1 ? nullptr : reinterpret_cast<const int8_t*>(r.take(size_t(a)*b));
            require(tensors.emplace(name, Tensor{int(a),int(b),scales,data}).second);
        }
        require(!r.left);
    }
    const Tensor& get(const string& name, int rows, int cols) const {
        auto& t=tensors.at(name);
        require(t.rows==rows && t.cols==cols);
        return t;
    }
};

// Two helpers share rows of large matrix products. A worker never calls JNI.
class Pool {
    mutex lock;
    condition_variable start, done;
    int epoch=0, pending=0;
    bool quit=false;
    function<void(int)> work;
    vector<thread> workers;
    void worker(int id) {
        unique_lock<mutex> guard(lock);
        int last=0;
        while (true) {
            start.wait(guard,[&]{return quit || last!=epoch;});
            if (quit) return;
            last=epoch;
            guard.unlock();
            work(id);
            guard.lock();
            if (--pending==0) done.notify_one();
        }
    }
public:
    Pool() {
        workers.reserve(2);
        for(int i=1;i<=2;i++) {
            try { workers.emplace_back([this,i]{worker(i);}); }
            catch(...) { break; }
        }
    }
    ~Pool() {
        {lock_guard<mutex> guard(lock); quit=true;}
        start.notify_all();
        for(auto& t:workers)t.join();
    }
    template<class F> void split(int size,F f) {
        int n=1+int(workers.size());
        if(n==1){ f(0,size); return; }
        unique_lock<mutex> guard(lock);
        work=[&](int id){f(id*size/n,(id+1)*size/n);};
        pending=n-1;
        epoch++;
        guard.unlock(); start.notify_all();
        work(0);
        guard.lock();
        done.wait(guard,[&]{return pending==0;});
        work=nullptr;
    }
};

inline int dot(const int8_t *x, const int8_t *y, int n) {
#if defined(__aarch64__)
    int32x4_t a=vdupq_n_s32(0),b=a;
    for(int i=0;i<n;i+=16) {
        auto u=vld1q_s8(x+i),v=vld1q_s8(y+i);
        a=vpadalq_s16(a,vmull_s8(vget_low_s8(u),vget_low_s8(v)));
        b=vpadalq_s16(b,vmull_high_s8(u,v));
    }
    return vaddvq_s32(vaddq_s32(a,b));
#elif defined(__AVX2__)
    auto sum=_mm256_setzero_si256();
    for(int i=0;i<n;i+=16) {
        auto u=_mm256_cvtepi8_epi16(_mm_loadu_si128(reinterpret_cast<const __m128i*>(x+i)));
        auto v=_mm256_cvtepi8_epi16(_mm_loadu_si128(reinterpret_cast<const __m128i*>(y+i)));
        sum=_mm256_add_epi32(sum,_mm256_madd_epi16(u,v));
    }
    auto s=_mm_add_epi32(_mm256_extracti128_si256(sum,1),_mm256_castsi256_si128(sum));
    s=_mm_hadd_epi32(s,s);
    return _mm_cvtsi128_si32(_mm_hadd_epi32(s,s));
#else
    int sum=0;
    for(int i=0;i<n;i++) sum+=int(x[i])*int(y[i]);
    return sum;
#endif
}
Vec product(Pool& pool, const Tensor& matrix, const Vec& input, const float* bias=nullptr) {
    int m=matrix.rows,d=matrix.cols, n=int(input.size())/d;
    require(n>0 && size_t(n*d)==input.size());
    Vec out(m*n),scales(n);
    vector<int8_t> quant(input.size());
    for(int i=0;i<n;i++) {
        auto v=input.data()+i*d;
        float peak=1e-12f;
        for(int j=0;j<d;j++) peak=max(peak,abs(v[j]));
        float factor=127.f/peak;
        scales[i]=peak/127.f;
        for(int j=0;j<d;j++)quant[i*d+j]=int8_t(roundf(v[j]*factor));
    }
    pool.split(m,[&](int begin,int end){
        for(int j=begin;j<end;j++) {
            auto row=matrix.data+j*d;
            for(int i=0;i<n;i++) {
                float s=float(dot(row,quant.data()+i*d,d))*matrix.values[j]*scales[i];
                out[i*m+j]=bias ? s+bias[j] : s;
            }
        }
    });
    return out;
}
struct Cache { Vec k,v; };
struct Interrupted {};
// Marian uses post-LN, swish, positions starting at 0, and a pad token
// to start decoding. NLLB uses pre-LN, ReLU and a forced target token.
template<bool marian,bool bible=false> struct Network {
    static constexpr int width=(marian&&!bible) ? 512 : 1024, layers=marian ? 6 : 12;
    const int vocab;
    const Weights weights;
    const Tensor& shared;
    function<bool()> cancelled;
    Pool pool;
    array<Cache,layers> past,cross;
    Network(const void* data,jlong size,int tokens,function<bool()> stop)
      : vocab(tokens),weights(data,size),shared(weights.get("model.shared.weight",vocab,width)),cancelled(std::move(stop)) {}
    void check() {
        if(cancelled()) throw Interrupted{};
    }
    Vec linear(const string& key,const Vec& input,int m=width,int d=width) {
        return product(pool,weights.get(key+".weight",m,d),input,weights.get(key+".bias",1,m).values);
    }
    Vec norm(const string& key, const Vec& input) {
        auto scale=weights.get(key+".weight",1,width).values,bias=weights.get(key+".bias",1,width).values;
        Vec output(input.size());
        for(size_t i=0;i<input.size();i+=width) {
            float mean=0,variance=0;
            for(int j=0;j<width;j++)mean+=input[i+j];
            mean/=width;
            for(int j=0;j<width;j++){
                float z=input[i+j]-mean;
                variance+=z*z;
            }
            float inv=1.f/sqrtf(variance/width+1e-5f);
            for(int j=0;j<width;j++)output[i+j]=(input[i+j]-mean)*inv*scale[j]+bias[j];
        }
        return output;
    }
    Vec embed(const vector<int>& ids,int offset) {
        Vec x(ids.size()*width);
        for(size_t i=0;i<ids.size();i++) {
            int id=ids[i];
            require(id>=0 && id<vocab);
            float fac=sqrtf(float(width))*shared.values[id];
            for(int j=0;j<width;j++)x[i*width+j]=shared.data[id*width+j]*fac;
            for(int j=0;j<width/2;j++) {
                float phase=((marian ? 0 : 2)+offset+int(i))*expf(-logf(10000.f)*j/(width/2-(marian ? 0 : 1)));
                x[i*width+j]+=sinf(phase);
                x[i*width+j+width/2]+=cosf(phase);
            }
        }
        return x;
    }
    void add(Vec& x,const Vec& diff) {
        require(x.size()==diff.size());
        for(size_t i=0;i<x.size();i++)x[i]+=diff[i];
    }
    void project(Cache& cache,const string& key,const Vec& x) {
        auto k=linear(key+".k_proj",x),v=linear(key+".v_proj",x);
        cache.k.insert(cache.k.end(),k.begin(),k.end());
        cache.v.insert(cache.v.end(),v.begin(),v.end());
    }
    void attend(Vec& x,const string& key,Cache& kv,bool self) {
        auto z=marian ? x : norm(key+"_layer_norm",x);
        auto q=linear(key+".q_proj",z);
        if(self)project(kv,key,z);
        int count=int(kv.k.size())/width;
        Vec mix(x.size()),scores(count);
        for(int i=0;i<int(q.size());i+=depth) {
            float best=-INFINITY;
            for(int j=0;j<count;j++) {
                float logit=0;
                auto k=kv.k.data()+j*width+(i%width);
                for(int p=0;p<depth;p++)logit+=q[i+p]*k[p];
                scores[j]=logit*.125f;
                best=max(best,scores[j]);
            }
            float sum=0;
            for(auto& s:scores) {s=expf(s-best);sum+=s;}
            for(int j=0;j<count;j++){
                float factor=scores[j]/sum;
                auto v=kv.v.data()+j*width+(i%width);
                for(int p=0;p<depth;p++)mix[i+p]+=factor*v[p];
            }
        }
        add(x,linear(key+".out_proj",mix));
        if(marian)x=norm(key+"_layer_norm",x);
    }
    void feed(Vec& x,const string& layer) {
        auto h=linear(layer+"fc1",marian ? x : norm(layer+"final_layer_norm",x),4*width,width);
        for(auto& v:h)v=marian&&!bible ? v/(1.f+expf(-v)) : max(0.f,v);
        add(x,linear(layer+"fc2",h,width,4*width));
        if(marian)x=norm(layer+"final_layer_norm",x);
    }
    string dec(int i){return "model.decoder.layers."+to_string(i)+".";}
    void encode(const vector<int>& src) {
        auto x=embed(src,0);
        for(int i=0;i<layers;i++){
            check();
            auto key="model.encoder.layers."+to_string(i)+".";
            Cache kv;
            attend(x,key+"self_attn",kv,true);
            feed(x,key);
        }
        if(!marian)x=norm("model.encoder.layer_norm",x);
        for(int i=0;i<layers;i++) {
            check();
            project(cross[i],dec(i)+"encoder_attn",x);
        }
    }
    Vec step(int token,int pos) {
        auto x=embed({token},pos);
        for(int i=0;i<layers;i++) {
            if(i%4==0)check();
            auto key=dec(i);
            attend(x,key+"self_attn",past[i],true);
            attend(x,key+"encoder_attn",cross[i],false);
            feed(x,key);
        }
        return marian ? x : norm("model.decoder.layer_norm",x);
    }
    // Bounded beam search for Marian and NLLB. Paths share the projected
    // encoder memory and retain separate decoder key/value histories.
    // Compare completed candidates by how likely they make the original tokens.
    // Teacher forcing scores the real input; it does not generate a new paraphrase.
    float reconstruction(const vector<int>& src,int language,const vector<int>& candidate){
        check();
        past={}; cross={};
        vector<int> reverse{language};
        reverse.insert(reverse.end(),candidate.begin(),candidate.end());
        reverse.push_back(2);
        encode(reverse);
        step(2,0);
        double total=0;
        for(size_t i=1;i<src.size();++i){
            auto logits=product(pool,shared,step(src[i-1],int(i)));
            float high=*max_element(logits.begin(),logits.end());
            double norm=0;
            for(float v:logits)norm+=expf(v-high);
            total+=logits[src[i]]-high-log(norm);
        }
        return float(total/(src.size()-1));
    }
    vector<int> beam(int limit,int language=0,const vector<int>* src=nullptr) {
        struct State {vector<int> ids; float score=0; array<Cache,layers> history;};
        struct Option {float score; int token, parent;};
        constexpr int count=marian?3:2, end=bible?524:marian?0:2;
        vector<State> paths(1);
        float best=-INFINITY;
        vector<int> answer,other;
        float runner=-INFINITY;
        auto better=[](const Option& a,const Option& b){return a.score>b.score;};
        const float* bias=marian ? weights.get("final_logits_bias",1,vocab).values : nullptr;
        if(!marian)paths[0].history.swap(past); // forced <eos> already decoded
        for(int pos=0;pos<limit && !paths.empty();pos++){
            vector<Option> choices;
            for(int i=0;i<int(paths.size());i++){
                auto& state=paths[i];
                past.swap(state.history);
                auto h=step(pos ? state.ids.back():(marian?vocab-1:language),marian?pos:pos+1);
                past.swap(state.history);
                auto scores=product(pool,shared,h,bias);
                if(marian){
                    scores[bible?783:1]=scores[vocab-1]=-INFINITY;
                    if(bible)scores[782]=-INFINITY;
                }else{
                    scores[0]=scores[1]=scores[3]=-INFINITY;
                    fill(scores.begin()+256001,scores.end(),-INFINITY);
                }
                float high=*max_element(scores.begin(),scores.end());
                double sum=0;
                for(float v:scores)sum+=expf(v-high);
                float delta=state.score-high-float(log(sum));
                if(pos && count_if(scores.begin(),scores.end(),[&](float v){return v>scores[end];})<count){
                    float merit=(scores[end]+delta)/float(pos+1);
                    if(merit>best){
                        if(src){runner=best;other=std::move(answer);}
                        best=merit;answer=state.ids;
                    }else if(src&&merit>runner){runner=merit;other=state.ids;}
                }
                scores[end]=-INFINITY;
                for(int top=0;top<count;top++){
                    int tok=int(max_element(scores.begin(),scores.end()-1)-scores.begin());
                    choices.push_back({scores[tok]+delta,tok,i});
                    scores[tok]=-INFINITY;
                }
            }
            sort(choices.begin(),choices.end(),better);
            if(!answer.empty() && (choices[0].score/(pos+2)<=best || pos>=int(answer.size())+8))break;
            vector<State> next;
            next.reserve(count);
            for(auto& candidate:choices){
                auto& parent=paths[candidate.parent];
                auto ids=parent.ids;
                ids.push_back(candidate.token);
                bool repeat=false;
                for(int n=1;n<=min(10,int(ids.size())/4);n++)
                    if(equal(ids.end()-4*n,ids.end()-n,ids.end()-3*n)){repeat=true;break;}
                if(repeat)continue;
                next.push_back({std::move(ids),candidate.score,parent.history});
                if(next.size()==count)break;
            }
            paths.swap(next);
        }
        if(answer.empty())throw length_error("incomplete");
        if(src && src->size()<=22 && !other.empty() && answer.size()<=32 && other.size()<=32 &&
           runner+0.38f>best && other.size()*2>=answer.size() && answer.size()*2>=other.size()){
            float primary=reconstruction(*src,language,answer);
            float alternate=reconstruction(*src,language,other);
            if(runner+0.65f*(alternate-primary)>best+0.03f)return other;
        }
        return answer;
    }
    vector<int> translate(const vector<int>& src, int target, bool compare=false, bool rerank=false) {
        require(src.size()>=(marian?2u:3u) && src.size()<=maxInput+2 && src.back()==(bible?524:marian?0:2));
        if(!marian)require(src.front()>=256001 && src.front()<=256202 && target>=256001 && target<=256202);
        encode(src);
        if(marian && target<-2 && target!=-3)return beam(min(maxOutput,4*int(src.size())+16));
        if(!marian){
            step(2,0); // decoder_start_token_id, then forced target language
            if(compare&&src.size()<=34)return beam(min(maxOutput,4*int(src.size())+16),target,rerank?&src:nullptr);
        }
        vector<int> result;
        int token=marian ? vocab-1 : target;
        constexpr int eos=bible ? 524 : marian ? 0 : 2;
        for(int pos=1;pos<=maxOutput;pos++) {
            auto logits=product(pool,shared,step(token,marian ? pos-1 : pos),
                marian ? weights.get("final_logits_bias",1,vocab).values : nullptr);
            token=eos;
            for(int i=bible?0:marian?2:4;i<=(marian?vocab-2:256000);i++) if((!bible||(i!=782&&i!=783))&&logits[i]>logits[token])token=i;
            if(token==eos && !result.empty())return result;
            if(token==eos)break;
            result.push_back(token);
            int n=int(result.size());
            for(int span=1;span<=min(12,n/5);span++){
                if(equal(result.end()-5*span,result.end()-span,result.end()-4*span))
                    throw length_error("loop");
            }
        }
        throw length_error("length");
    }
};
#include "mad49.inc"
}
static jintArray infer(JNIEnv* env,jobject buffer,jintArray input,jint target,jobject caller,bool compare,bool rerank=false) {
    try {
        require(buffer && input && caller);
        auto n=env->GetArrayLength(input);
        require(n>=2 && n<=maxInput+2);
        vector<int> src(n);
        env->GetIntArrayRegion(input,0,n,src.data());
        auto interrupted=env->GetMethodID(env->GetObjectClass(caller),"isInterrupted","()Z");
        if(env->ExceptionCheck())return nullptr;
        auto data=env->GetDirectBufferAddress(buffer);
        auto size=env->GetDirectBufferCapacity(buffer);
        auto stop=[&]{return env->CallBooleanMethod(caller,interrupted) || env->ExceptionCheck();};
        require(target>=-69667);
        auto output=target==0?mad::T5(data,size,stop).translate(src):target==-69667 || target==-3?Network<true,true>(data,size,69667,stop).translate(src,target):target<0
            ? Network<true>(data,size,target==-1?64110:target==-2?64172:-target,stop).translate(src,target)
            : Network<false>(data,size,256206,stop).translate(src,target,compare,rerank);
        auto result=env->NewIntArray(jsize(output.size()));
        if(result)env->SetIntArrayRegion(result,0,jsize(output.size()),output.data());
        return result;
    } catch(const Interrupted&) {
        if(!env->ExceptionCheck())env->ThrowNew(env->FindClass("java/lang/InterruptedException"),"cancelled");
    } catch(const length_error&) {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),"generation stopped");
    } catch(...) {
        env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"),"invalid model or out of memory");
    }
    return nullptr;
}
extern "C" JNIEXPORT jintArray JNICALL Java_ru_fraza_translate_Native48_generate(
        JNIEnv* env,jclass,jobject buffer,jintArray input,jint target,jobject caller) {
    return infer(env,buffer,input,target,caller,false);
}
extern "C" JNIEXPORT jintArray JNICALL Java_ru_fraza_translate_Native48_generateBeam(
        JNIEnv* env,jclass,jobject buffer,jintArray input,jint target,jobject caller) {
    return infer(env,buffer,input,target,caller,true);
}

extern "C" JNIEXPORT jintArray JNICALL Java_ru_fraza_translate_Native48_generateRanked(
        JNIEnv* env,jclass,jobject buffer,jintArray input,jint target,jobject caller) {
    return infer(env,buffer,input,target,caller,true,true);
}
