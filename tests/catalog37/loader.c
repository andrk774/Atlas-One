/* Compile as a separate arm64-v8a probe with the Android NDK. No library is loaded on another ABI or 4 KiB pages. */
#include <stdio.h>
#include <unistd.h>
#include <dlfcn.h>
#include <string.h>
int main(int argc,char **argv) {
#if !defined(__ANDROID__) || !defined(__aarch64__)
    (void)argc;(void)argv;
    fputs("SKIP: Android ARM64 required\n",stderr);return 77;
#else
    if(sysconf(_SC_PAGESIZE)!=16384){fputs("SKIP: 16 KiB required\n",stderr);return 77;}
    if(argc<2)return 2;
    int misses=0;
    for(int i=1;i<argc;i++){
        const char *s=argv[i];
        if(strncmp(s,"lib",3)||strchr(s,'/')||strlen(s)<7||strcmp(s+strlen(s)-3,".so"))return 2;
        void *handle=dlopen(s,RTLD_NOW|RTLD_LOCAL);
        if(!handle){fprintf(stderr,"FAIL %s %s\n",s,dlerror());misses++;continue;}
        printf("LOADED %s\n",s);dlclose(handle);
    }
    return !!misses;
#endif
}
