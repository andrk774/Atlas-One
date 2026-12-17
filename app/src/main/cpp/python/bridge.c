#include <jni.h>
#include <tree_sitter/api.h>
#include <stdlib.h>
#include <string.h>
extern const TSLanguage *tree_sitter_python(void);
enum { LIMIT=5000, FIELDS=6 };
typedef struct {jint data[2+LIMIT*FIELDS];int count;int visits;} Output;
static const char *tags[]={"","function_definition","class_definition","if_statement","elif_clause","else_clause","for_statement","while_statement","try_statement","except_clause","finally_clause","match_statement","case_clause","call","return_statement","raise_statement","break_statement","continue_statement","ERROR","conditional_expression","yield"};
static void visit(TSNode n,Output *o,int parent,int depth){
    if(depth>180 || o->count>=LIMIT || ++o->visits>150000){o->data[0]=1;return;}
    const char *type=ts_node_type(n);
    int k=0;
    for(int i=1;i<sizeof(tags)/sizeof(tags[0]);i++) if(!strcmp(type,tags[i])){k=i;break;}
    if(ts_node_is_missing(n))k=18;
    if(k){
        const char *field=k==1||k==2?"name":k==13?"function":k==3||k==4||k==7?"condition":k==11?"subject":NULL;
        TSNode label=field?ts_node_child_by_field_name(n,field,strlen(field)):n;
        if(ts_node_is_null(label))label=n;
        jint *row=o->data+2+o->count*FIELDS;
        row[0]=k;row[1]=ts_node_start_point(n).row+1;row[2]=ts_node_start_byte(label);
        row[3]=ts_node_end_byte(label);row[4]=parent;row[5]=ts_node_end_point(n).row+1;
        parent=o->count++;
    }
    uint32_t total=ts_node_named_child_count(n);
    for(uint32_t i=0;i<total && !o->data[0];i++)visit(ts_node_named_child(n,i),o,parent,depth+1);
}
JNIEXPORT jintArray JNICALL Java_ru_lab_PyTree_parse(JNIEnv *env,jclass clazz,jbyteArray src){
    int len=(*env)->GetArrayLength(env,src);
    if(len<0||len>524288)return NULL;
    TSParser *p=ts_parser_new();
    if(!p || !ts_parser_set_language(p,tree_sitter_python())){if(p)ts_parser_delete(p);return NULL;}
    ts_parser_set_timeout_micros(p,3000000);
    jbyte *buf=(*env)->GetByteArrayElements(env,src,NULL);
    if(!buf){ts_parser_delete(p);return NULL;}
    TSTree *tree=ts_parser_parse_string(p,NULL,(char*)buf,len);
    (*env)->ReleaseByteArrayElements(env,src,buf,JNI_ABORT);
    ts_parser_delete(p);
    if(!tree)return NULL;
    Output *o=calloc(1,sizeof(Output));
    if(!o){ts_tree_delete(tree);return NULL;}
    TSNode root=ts_tree_root_node(tree);o->data[1]=ts_node_has_error(root);
    visit(root,o,-1,0);ts_tree_delete(tree);
    int size=2+o->count*FIELDS;
    jintArray result=(*env)->NewIntArray(env,size);
    if(result)(*env)->SetIntArrayRegion(env,result,0,size,o->data);
    free(o);return result;
}
