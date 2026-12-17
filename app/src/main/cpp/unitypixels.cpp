#include <jni.h>
#include "codec/astc.h"
#include "codec/etc.h"
#include "codec/bcn.h"
#include <cstdlib>
#include <cstring>
#include <cstdint>

// One mip per call. Java supplies a top-down ARGB destination, Unity rows start at the bottom.
extern "C" JNIEXPORT jboolean JNICALL Java_ru_unity_Pixels_unpack
  (JNIEnv* env,jclass,jbyteArray input,jintArray result,jint w,jint h,jint format) {
    if (!input || !result || w<1 || h<1 || w>16384 || h>16384 ||
        (int64_t)w*h>16777216 || env->GetArrayLength(result)!=w*h) return false;
    const int sizes[]={4,5,6,8,10,12};
    int block=4, bytes=16;
    if(format>=48 && format<=59) block=sizes[(format-48)%6];
    else switch(format){
        case 10: case 26: case 34: case 41: case 42: case 45: case 46: bytes=8; break;
        case 12: case 25: case 27: case 43: case 44: case 47: break;
        default: return false;
    }
    size_t n=((w+block-1)/block)*((h+block-1)/block)*bytes;
    if(n!=(size_t)env->GetArrayLength(input))return false;
    // Keep the encoded block buffer padded for vector and unaligned reads.
    auto base=(uint8_t*)std::calloc(n+64,1);
    auto out=(uint32_t*)std::calloc(w*h,4);
    if(!base || !out){free(base);free(out);return false;}
    auto src=base+32;
    env->GetByteArrayRegion(input,0,n,(jbyte*)src);
    int ok=0;
    if(!env->ExceptionCheck())switch(format){
        case 10:ok=decode_bc1(src,w,h,out);break;
        case 12:ok=decode_bc3(src,w,h,out);break;
        case 25:ok=decode_bc7(src,w,h,out);break;
        case 26:ok=decode_bc4(src,w,h,out);break;
        case 27:ok=decode_bc5(src,w,h,out);break;
        case 34:ok=decode_etc1(src,w,h,out);break;
        case 41:ok=decode_eacr(src,w,h,out);break;
        case 42:ok=decode_eacr_signed(src,w,h,out);break;
        case 43:ok=decode_eacrg(src,w,h,out);break;
        case 44:ok=decode_eacrg_signed(src,w,h,out);break;
        case 45:ok=decode_etc2(src,w,h,out);break;
        case 46:ok=decode_etc2a1(src,w,h,out);break;
        case 47:ok=decode_etc2a8(src,w,h,out);break;
        default:ok=decode_astc(src,w,h,block,block,out);
    }
    free(base);
    if(ok)for (int row=0;row<h && !env->ExceptionCheck();row++)
        env->SetIntArrayRegion(result,(h-row-1)*w,w,(jint*)(out+row*w));
    free(out);
    return ok!=0 && !env->ExceptionCheck();
}
