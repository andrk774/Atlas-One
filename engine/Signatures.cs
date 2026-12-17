using System;
using System.Text;
using System.Collections.Immutable;
using System.Linq;
using System.Reflection.Metadata;
using System.Reflection.Metadata.Ecma335;
using System.IO;

namespace Atlas {
    // ECMA-335 metadata is read directly. The image never enters the runtime loader.
    sealed class Signatures : ISignatureTypeProvider<string,Signatures.Env> {
        public struct Env {
            public string[] ClassArgs, MethodArgs;
            public int Depth;
        }
        static string Clean(string value) {
            if(value.Length>2048)throw new InvalidDataException("Name length");
            return value.IndexOfAny(new char[]{'\t','\n','\r','\0'})<0?value:throw new BadImageFormatException();
        }
        static string Full(string ns,string name) => Clean(ns==""?name:ns+"."+name);
        static string Join(ImmutableArray<string> a) {
            if(a.Length>256||a.Sum(x=>x.Length)>2048)throw new InvalidDataException("Signature length");
            return string.Join(", ",a);
        }
        public string GetPrimitiveType(PrimitiveTypeCode code)=>"System."+code.ToString();
        public string GetSZArrayType(string elem)=>elem+"[]";
        public string GetArrayType(string elem,ArrayShape shape) {
            if(shape.Rank<1||shape.Rank>32)throw new BadImageFormatException();
            return elem+"["+(shape.Rank==1?"*":new string(',',shape.Rank-1))+"]";
        }
        public string GetByReferenceType(string elem)=>elem+"&";
        public string GetPointerType(string elem)=>elem+"*";
        public string GetPinnedType(string elem)=>elem+" pinned";
        public string GetModifiedType(string mod,string elem,bool required)=>Clean(elem+(required?" modreq(":" modopt(")+mod+")");
        public string GetFunctionPointerType(MethodSignature<string> sig)=>"delegate*<"+Join(sig.ParameterTypes.Add(sig.ReturnType))+">";
        public string GetGenericInstantiation(string root, ImmutableArray<string> args){
            int i=root.LastIndexOf((char)96); 
            return Clean((i<0?root:root.Substring(0,i))+"<"+Join(args)+">");
        }
        public string GetGenericMethodParameter(Env ctx,int i)=> i>=0 && i<ctx.MethodArgs.Length?ctx.MethodArgs[i]:"!!"+i;
        public string GetGenericTypeParameter(Env ctx,int i)=> i>=0 && i<ctx.ClassArgs.Length?ctx.ClassArgs[i]:"!"+i;
        public string GetTypeFromDefinition(MetadataReader r,TypeDefinitionHandle h,byte raw){
            var t=r.GetTypeDefinition(h);string name=r.GetString(t.Name);
            for(int i=0;t.IsNested;i++){
                if(i>=24)throw new BadImageFormatException();
                t=r.GetTypeDefinition(t.GetDeclaringType());
                name=Clean(r.GetString(t.Name)+"."+name);
            }
            return Full(r.GetString(t.Namespace),name);
        }
        public string GetTypeFromReference(MetadataReader r,TypeReferenceHandle h,byte raw){
            var t=r.GetTypeReference(h);string name=r.GetString(t.Name);
            for(int i=0;t.ResolutionScope.Kind==HandleKind.TypeReference;i++){
                if(i>=24)throw new BadImageFormatException();
                t=r.GetTypeReference((TypeReferenceHandle)t.ResolutionScope);
                name=Clean(r.GetString(t.Name)+"."+name);
            }
            return Full(r.GetString(t.Namespace),name);
        }
        public string GetTypeFromSpecification(MetadataReader r,Env ctx,TypeSpecificationHandle h,byte raw){
            if(++ctx.Depth>32)throw new BadImageFormatException();
            return r.GetTypeSpecification(h).DecodeSignature(this,ctx);
        }
        public string Read(MetadataReader r) {
            var b=new StringBuilder();
            string S(StringHandle h)=>Clean(r.GetString(h));
            string[] G(GenericParameterHandleCollection a)=>a.Select(g=>S(r.GetGenericParameter(g).Name)).ToArray();
            void Row(string kind,EntityHandle h,string name,string value) {
                b.Append(kind).Append('\t').Append(MetadataTokens.GetToken(h)).Append('\t').Append(name).Append('\t').Append(value).Append('\n');
                if(b.Length>6*1024*1024)throw new InvalidDataException("Metadata limit");
            }
            if(!r.IsAssembly)throw new BadImageFormatException();
            b.Append("A\t").Append(S(r.GetAssemblyDefinition().Name)).Append('\n');
            foreach(var th in r.TypeDefinitions){
                var type=r.GetTypeDefinition(th);
                Row("T",th,S(type.Name),S(type.Namespace));
                var ctx=new Env{ClassArgs=G(type.GetGenericParameters()),MethodArgs=Array.Empty<string>()};
                foreach(var fh in type.GetFields()){
                    var f=r.GetFieldDefinition(fh);
                    Row("F",fh,S(f.Name),Clean(f.DecodeSignature(this,ctx)));
                }
                foreach(var mh in type.GetMethods()){
                    var m=r.GetMethodDefinition(mh);ctx.MethodArgs=G(m.GetGenericParameters());
                    var sig=m.DecodeSignature(this,ctx);
                    if(sig.ParameterTypes.Length>512)throw new BadImageFormatException();
                    string[] names=new string[sig.ParameterTypes.Length];
                    foreach(var ph in m.GetParameters()){
                        var param=r.GetParameter(ph);int ix=param.SequenceNumber-1;
                        if(ix>=0&&ix<names.Length)names[ix]=S(param.Name);
                    }
                    var parts=new StringBuilder(Clean(sig.ReturnType));
                    for(int i=0;i<names.Length;i++)parts.Append('\t').Append(Clean(sig.ParameterTypes[i])).Append('\t').Append(names[i]);
                    Row("M",mh,S(m.Name),parts.ToString());
                }
            }
            return b.ToString();
        }
    }
}
