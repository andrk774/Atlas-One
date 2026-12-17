// Self-authored, intentionally small named methods for the static review test.
#include <stdint.h>
static const uintptr_t descriptors[1]={0};
const uintptr_t g_MetadataRegistration[16]={[6]=1,[7]=(uintptr_t)descriptors,[12]=7};
int Counter_Add_m1111111111111111111111111111111111111111(int x,int y,void *unused){return x+y;}
int Counter_Seed_m2222222222222222222222222222222222222222(void *unused){return 42;}
int Counter_Larger_m3333333333333333333333333333333333333333(int a,int b,void *unused){return a>b?a:b;}
int Counter_Mixed_m4444444444444444444444444444444444444444(int x,void *unused){return x+10;}
int Counter_Mixed_m5555555555555555555555555555555555555555(int x,int y,void *unused){return x-y;}
int Counter_Affine_m6666666666666666666666666666666666666666(int x,int y,int z,void *unused){return x*y+z;}
int Counter_Limit_m7777777777777777777777777777777777777777(int x,int low,int high,void *unused){int v=x<low?low:x;return v>high?high:v;}
int Counter_Pick_m8888888888888888888888888888888888888888(int x,int y,void *unused){return x==0?y:y+1;}
int Counter_Repeat_m9999999999999999999999999999999999999999(int count,int factor,void *unused) {
    int acc=1;
    while (count>0) { acc=acc*factor+1; --count; }
    return acc;
}
__attribute__((visibility("protected"),noinline)) int Counter_Offset_maaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa(int x,void *unused){
    return x+5;
}
int Counter_Shift_mbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb(int x,void *unused){
    return Counter_Offset_maaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa(x,unused)+7;
}
