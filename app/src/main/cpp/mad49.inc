// MADLAD-400 T5. The read-only mapping is the original GGUF v2 checkpoint.
// No dynamic loading of code or imports from model files.
namespace mad {
constexpr int hidden=1024, wide=2048, ff=8192, dict=256000, blocks=32;
constexpr int hd=128;
static float half(const uint8_t* p) {
    // All stored FP16 values here are quantizer factors.
    static const auto table=[]{
        vector<float> output(65536);
        for(int n=0;n<65536;n++){
            int e=(n>>10)&31,man=n&1023;
            output[n]=(n&32768?-1.f:1.f)*ldexpf(e?1024+man:man,(e?e:1)-25);
        }
        return output;
    }();
    return table[p[0]+256*p[1]];
}
struct View {
    int m,d,type;
    const uint8_t* p;
    const float* real() const {return reinterpret_cast<const float*>(p);}
    int stride() const {return type==10?84:144;}
};
struct File {
    map<string,View> entries;
    File(const void* base,jlong len) {
        require(base && uintptr_t(base)%4==0 && (len==965486240 || len==1654597280));
        Reader r{static_cast<const uint8_t*>(base),size_t(len)};
        auto u64=[&]{
            uint64_t n;
            memcpy(&n,r.take(8),8);return n;
        };
        require(memcmp(r.take(4),"GGUF",4)==0 && r.integer()==2 && u64()==742 && u64()==0);
        constexpr size_t start=63136;
        for(int i=0;i<742;i++){
            auto n=u64();
            require(n>0&&n<=150);
            string name(reinterpret_cast<const char*>(r.take(n)),n);
            auto dimension=r.integer();
            require(dimension==1||dimension==2);
            auto d=u64(),m=dimension==2?u64():1;
            int type=r.integer();
            require(d<=8192 && m<=dict && (type==0 || type==10 || type==12));
            auto off=u64();
            auto count=type==0?m*d*4:m*d/256*(type==10?84:144);
            require(off%4==0&&off<=size_t(len)-start&&count<=size_t(len)-start-off);
            require(entries.emplace(name,View{int(m),int(d),type,static_cast<const uint8_t*>(base)+start+off}).second);
        }
        require((size_t(len)-r.left+31)/32*32==start);
    }
    const View& get(const string& key,int m,int d)const{
        const auto& v=entries.at(key);
        require(v.m==m&&v.d==d&&((v.type==0)==(m==1||m==32)));
        return v;
    }
};

// Products of sixteen unsigned (2- or 4-bit) weights with signed activations.
inline int dot16(const uint8_t* packed,const int8_t* x,int shift,int mask) {
#if defined(__aarch64__)
    auto w=vreinterpretq_s8_u8(vandq_u8(vshlq_u8(vld1q_u8(packed),vdupq_n_s8(-shift)),vdupq_n_u8(mask)));
    auto v=vld1q_s8(x);
    return vaddlvq_s16(vaddq_s16(vmull_s8(vget_low_s8(w),vget_low_s8(v)),vmull_high_s8(w,v)));
#elif defined(__SSSE3__)
    auto raw=_mm_loadu_si128(reinterpret_cast<const __m128i*>(packed));
    auto w=_mm_and_si128(_mm_srl_epi16(raw,_mm_cvtsi32_si128(shift)),_mm_set1_epi8(mask));
    auto v=_mm_loadu_si128(reinterpret_cast<const __m128i*>(x));
    auto a=_mm_maddubs_epi16(w,v);
    a=_mm_hadd_epi16(a,a);a=_mm_hadd_epi16(a,a);a=_mm_hadd_epi16(a,a);
    return int16_t(_mm_extract_epi16(a,0));
#else
    int total=0;
    for(int i=0;i<16;i++)total+=((packed[i]>>shift)&mask)*int(x[i]);
    return total;
#endif
}
inline void scale4(const uint8_t* p,int j,int& scale,int& low){
    const uint8_t* a=p+4;
    scale=j<4 ? a[j]&63 : (a[j+4]&15)|((a[j-4]>>6)<<4);
    low=j<4 ? a[j+4]&63 : (a[j+4]>>4)|((a[j]>>6)<<4);
}
inline float dotblock(const uint8_t* p,const int8_t* x,const int16_t* sums,bool two){
    int s=0,b=0;
    if(two){
        for(int i=0;i<16;i++){
            const uint8_t* packed=p+16+(i/8)*32+(i%2)*16;
            int v=dot16(packed,x+16*i,(i/2)%4*2,3);
            s+=v*(p[i]&15);b+=sums[i]*(p[i]>>4);
        }
        return s*half(p+80)-b*half(p+82);
    }
    for(int i=0;i<8;i++){
        int scale,low;scale4(p,i,scale,low);
        const uint8_t* packed=p+16+(i/2)*32;
        int v=dot16(packed,x+32*i,i%2*4,15)+dot16(packed+16,x+32*i+16,i%2*4,15);
        s+=v*scale;b+=(sums[2*i]+sums[2*i+1])*low;
    }
    return s*half(p)-b*half(p+2);
}
static Vec mul(Pool& pool,const View& v,const Vec& x){
    int m=v.m,d=v.d,n=int(x.size())/d;
    require(n>0 && int(x.size())==n*d && d%256==0);
    int cols=d/256,stride=v.stride();
    Vec y(n*m),sc(n*cols);
    vector<int8_t> q(x.size());
    vector<int16_t> sums(x.size()/16);
    for(int k=0;k<n*cols;k++){
        auto ptr=x.data()+256*k;
        float peak=1e-15f;
        for(int i=0;i<256;i++)peak=max(peak,abs(ptr[i]));
        float f=127.f/peak;
        sc[k]=peak/127.f;
        for(int i=0;i<256;i++){
            int value=int(nearbyintf(ptr[i]*f));
            q[k*256+i]=int8_t(value);
            sums[k*16+i/16]+=value;
        }
    }
    pool.split(m,[&](int first,int last){
        for(int row=first;row<last;row++){
            auto w=v.p+row*cols*stride;
            for(int i=0;i<n;i++){
                float sum=0;
                for(int k=0;k<cols;k++){
                    int j=i*cols+k;
                    sum+=sc[j]*dotblock(w+stride*k,q.data()+j*256,sums.data()+j*16,v.type==10);
                }
                y[i*m+row]=sum;
            }
        }
    });
    return y;
}
struct T5 {
    File file;
    function<bool()> cancel;
    Pool pool;
    Cache past[blocks],cross[blocks];
    T5(const void* b,jlong len,function<bool()> stop):file(b,len),cancel(std::move(stop)){}
    void check(){if(cancel())throw Interrupted{};}
    Vec embed(const vector<int>& ids) {
        auto& v=file.get("decoder.embed_tokens.weight",dict,hidden);
        Vec x(ids.size()*hidden);
        for(int i=0;i<int(ids.size());i++){
            require(ids[i]>=0 && ids[i]<dict);
            for(int j=0;j<hidden;j++){
                auto p=v.p+v.stride()*(ids[i]*4+j/256);
                int k=j%256;
                if(v.type==10) {
                    int q=(p[16+(k/128)*32+k%32]>>((k/32)%4*2))&3;
                    int a=p[k/16];
                    x[i*hidden+j]=half(p+80)*(a&15)*q-half(p+82)*(a>>4);
                }else{
                    int scale,low;scale4(p,k/32,scale,low);
                    int q=(p[16+(k/64)*32+k%32]>>((k/32)%2*4))&15;
                    x[i*hidden+j]=half(p)*scale*q-half(p+2)*low;
                }
            }
        }
        return x;
    }
    Vec norm(const string& key,const Vec& x){
        auto s=file.get(key+".weight",1,hidden).real();
        Vec out(x.size());
        for(size_t i=0;i<x.size();i+=hidden){
            float sum=0;
            for(int j=0;j<hidden;j++)sum+=x[i+j]*x[i+j];
            float f=1.f/sqrtf(sum/hidden+1e-6f);
            for(int j=0;j<hidden;j++)out[i+j]=s[j]*f*x[i+j];
        }
        return out;
    }
    Vec linear(const string& key,const Vec& x,int m,int d=hidden) {
        return mul(pool,file.get(key+".weight",m,d),x);
    }
    void residual(Vec& x,const Vec& h){
        require(x.size()==h.size());
        for(size_t i=0;i<x.size();i++)x[i]+=h[i];
    }
    void feed(Vec& x,const string& key){
        auto h=norm(key+"layer_norm",x);
        auto y=linear(key+"DenseReluDense.wi_0",h,ff);
        auto gate=linear(key+"DenseReluDense.wi_1",h,ff);
        for(size_t i=0;i<y.size();i++){
            float v=y[i];
            y[i]=gate[i]*.5f*v*(1.f+tanhf(.79788456f*(v+.044715f*v*v*v)));
        }
        residual(x,linear(key+"DenseReluDense.wo",y,hidden,ff));
    }
    void project(Cache& cache,const string& key,const Vec& x) {
        auto k=linear(key+"k",x,wide),v=linear(key+"v",x,wide);
        cache.k.insert(cache.k.end(),k.begin(),k.end());
        cache.v.insert(cache.v.end(),v.begin(),v.end());
    }
    static int bucket(int distance,bool both) {
        int count=both?16:32,exact=count/2;
        int d=abs(distance);
        int offset=both && distance>0?count:0;
        if(d<exact)return offset+d;
        return offset+min(count-1,exact+int(log(float(d)/exact)/log(128.f/exact)*(count-exact)));
    }
    void attend(Vec& x,const string& key,Cache& kv,bool encoder,bool self,int pos) {
        auto z=norm(key+"layer_norm",x);
        auto sub=key+(self?"SelfAttention.":"EncDecAttention.");
        if(self)project(kv,sub,z);
        const float* bias=self?file.get(string(encoder?"encoder":"decoder")+
                ".block.0.layer.0.SelfAttention.relative_attention_bias.weight",32,16).real():nullptr;
        auto q=linear(sub+"q",z,wide);
        int count=int(kv.k.size())/wide;
        Vec mix(q.size()),scores(count);
        for(int i=0;i<int(q.size());i+=hd){
            float high=-INFINITY;
            for(int j=0;j<count;j++){
                float score=bias?bias[bucket(j-pos-i/wide,encoder)*16+(i%wide)/hd]:0;
                auto row=kv.k.data()+j*wide+i%wide;
                for(int k=0;k<hd;k++)score+=q[i+k]*row[k];
                high=max(high,score);scores[j]=score;
            }
            float sum=0;
            for(auto& s:scores){s=expf(s-high);sum+=s;}
            for(int j=0;j<count;j++){
                float f=scores[j]/sum;
                auto row=kv.v.data()+j*wide+i%wide;
                for(int k=0;k<hd;k++)mix[i+k]+=row[k]*f;
            }
        }
        residual(x,linear(sub+"o",mix,hidden,wide));
    }
    string dec(int i){return "decoder.block."+to_string(i)+".layer.";}
    vector<int> translate(const vector<int>& ids) {
        require(ids.size()>=3 && ids.size()<=maxInput+4 && ids.back()==2);
        auto x=embed(ids);
        for(int i=0;i<blocks;i++) {
            check();
            auto key="encoder.block."+to_string(i)+".layer.";
            Cache kv;
            attend(x,key+"0.",kv,true,true,0);
            feed(x,key+"1.");
        }
        x=norm("encoder.final_layer_norm",x);
        for(int i=0;i<blocks;i++) {
            check();project(cross[i],dec(i)+"1.EncDecAttention.",x);
        }
        int token=0;
        vector<int> output;
        int limit=min(maxOutput,4*int(ids.size())+12);
        for(int pos=0;pos<limit;pos++){
            auto state=embed({token});
            for(int i=0;i<blocks;i++){
                if(i%4==0)check();
                auto layer=dec(i);
                attend(state,layer+"0.",past[i],false,true,pos);
                attend(state,layer+"1.",cross[i],false,false,pos);
                feed(state,layer+"2.");
            }
            auto logits=linear("lm_head",norm("decoder.final_layer_norm",state),dict);
            token=int(max_element(logits.begin()+2,logits.end())-logits.begin());
            if(token==2 && !output.empty())return output;
            if(token==2)break;
            output.push_back(token);
            for(int n=1;n<=min(12,int(output.size())/4);n++)
                if(equal(output.end()-4*n,output.end()-n,output.end()-3*n))throw length_error("repeat");
        }
        throw length_error("incomplete");
    }
};
}
