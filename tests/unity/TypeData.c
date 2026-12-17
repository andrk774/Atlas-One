// Synthetic type descriptors. No Unity SDK, game data or executable functions.
#include <stdint.h>
typedef struct {uintptr_t payload; uint32_t flags;} Desc;
typedef struct {const Desc* element; unsigned char rank;} Array;
typedef struct {int count;const Desc** values;} Args;
typedef struct {const Desc* base;const Args* inst;} Generic;
#define TY(code) ((code)<<16)
static const Desc i32={0,TY(8)},byref={0,TY(8)|(1u<<29)},text={0,TY(14)};
static const Desc vector={(uintptr_t)&i32,TY(29)};
static const Array rank2={&i32,2};
static const Desc grid={(uintptr_t)&rank2,TY(20)};
static const Desc t={0,TY(19)},u={1,TY(30)};
static const Desc complex={0,TY(18)};
static const Desc *arguments[]={&text,&vector};
static const Args actual={2,arguments};
static const Generic generic={&complex,&actual};
static const Desc instance={(uintptr_t)&generic,TY(21)};
static const Desc *table[58]={[50]=&grid,[51]=&instance,[52]=&i32,[53]=&byref,[54]=&vector,[55]=&t,[56]=&u,[57]=&text};
__attribute__((visibility("default"))) const uintptr_t g_MetadataRegistration[16]={[6]=58,[7]=(uintptr_t)table,[12]=1};
