// Only the packaged, fixed-name AtlasEngine is loaded. User input is a byte array.
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <android/log.h>
#include <dirent.h>
#define LOG(s) __android_log_write(ANDROID_LOG_INFO,"AtlasEngine",s)
typedef void *ptr;
extern void mono_set_assemblies_path(const char*);
extern void mono_assembly_setrootdir(const char*);
extern int monovm_initialize(int,const char**,const char**);
extern ptr mono_jit_init_version(const char*,const char*);
extern ptr mono_domain_assembly_open(ptr,const char*);
extern ptr mono_assembly_get_image(ptr);
extern ptr mono_class_from_name(ptr,const char*,const char*);
extern ptr mono_class_get_method_from_name(ptr,const char*,int);
extern ptr mono_array_new(ptr,ptr,uintptr_t);
extern ptr mono_get_byte_class(void);
extern char *mono_array_addr_with_size(ptr,int,uintptr_t);
extern uintptr_t mono_array_length(ptr);
extern ptr mono_runtime_invoke(ptr,ptr,void**,ptr*);
static ptr domain,method;
static int tried=0;
static int boot(const char *dir,const char *native) {
    if(tried++)return method!=NULL;
    static char app[1024], search[1024], tpa[131072],engine[1024];
    if(strlen(dir)>960||strlen(native)>960)return 0;
    snprintf(app,sizeof(app),"%s/",dir);
    snprintf(search,sizeof(search),"%s/",native);
    snprintf(engine,sizeof(engine),"%s/AtlasEngine.dll",dir);
    DIR *folder=opendir(dir);if(!folder)return 0;
    struct dirent *it;size_t pos=0;
    while((it=readdir(folder))!=NULL){
        size_t n=strlen(it->d_name);
        if(n<5||strcmp(it->d_name+n-4,".dll"))continue;
        int len=snprintf(tpa+pos,sizeof(tpa)-pos,"%s%s%s",pos?":":"",app,it->d_name);
        if(len<0||(size_t)len>=sizeof(tpa)-pos){closedir(folder);return 0;}
        pos+=len;
    }
    closedir(folder);
    setenv("DOTNET_SYSTEM_GLOBALIZATION_INVARIANT","1",1);
    setenv("DOTNET_EnableDiagnostics","0",1);
    setenv("HOME",dir,1);
    const char *keys[]={"TRUSTED_PLATFORM_ASSEMBLIES","APP_CONTEXT_BASE_DIRECTORY","APP_PATHS","NATIVE_DLL_SEARCH_DIRECTORIES","System.Globalization.Invariant"};
    const char *vals[]={tpa,app,app,search,"true"};
    LOG("Initializing runtime");
    if(monovm_initialize(5,keys,vals)!=0)return 0;
    mono_assembly_setrootdir(dir);
    mono_set_assemblies_path(dir);
    domain=mono_jit_init_version("Atlas","v4.0.30319");
    if(!domain)return 0;
    LOG("Loading built-in engine");
    ptr assembly=mono_domain_assembly_open(domain,engine);
    if(!assembly)return 0;
    ptr cls=mono_class_from_name(mono_assembly_get_image(assembly),"Atlas","Engine");
    if(!cls)return 0;
    method=mono_class_get_method_from_name(cls,"Run",2);
    return method!=NULL;
}
JNIEXPORT jbyteArray JNICALL Java_ru_unity_AtlasBridge_analyze(JNIEnv *e,jclass cls,jstring root,jstring lib,jbyteArray src,jint mode) {
    const char *dir=(*e)->GetStringUTFChars(e,root,NULL);
    if(!dir)return NULL;
    const char *native=(*e)->GetStringUTFChars(e,lib,NULL);
    int ok=native&&boot(dir,native);
    if(native)(*e)->ReleaseStringUTFChars(e,lib,native);
    (*e)->ReleaseStringUTFChars(e,root,dir);
    if(!ok)return NULL;
    int len=(*e)->GetArrayLength(e,src);
    if(len<=0||len>(32<<20))return NULL;
    ptr bytes=mono_array_new(domain,mono_get_byte_class(),len);
    if(!bytes)return NULL;
    (*e)->GetByteArrayRegion(e,src,0,len,(jbyte*)mono_array_addr_with_size(bytes,1,0));
    if((*e)->ExceptionCheck(e))return NULL;
    ptr exception=NULL,args[]={bytes,&mode};
    LOG("Static analysis");
    ptr output=mono_runtime_invoke(method,NULL,args,&exception);
    if(exception||!output)return NULL;
    uintptr_t size=mono_array_length(output);
    if(!size||size>(32<<20))return NULL;
    jbyteArray result=(*e)->NewByteArray(e,(jsize)size);
    if(result)(*e)->SetByteArrayRegion(e,result,0,size,(const jbyte*)mono_array_addr_with_size(output,1,0));
    LOG("Completed");
    return result;
}
