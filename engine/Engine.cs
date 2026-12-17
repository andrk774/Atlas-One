using System;
using System.IO;
using System.Text;
using System.Linq;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using System.Reflection.PortableExecutable;
using ICSharpCode.Decompiler;
using ICSharpCode.Decompiler.Metadata;
using ICSharpCode.Decompiler.CSharp;

namespace Atlas {
    // Never resolve paths, exports, PDBs or URLs from the selected managed image.
    sealed class LocalOnly : IAssemblyResolver, IDisposable {
        readonly Dictionary<string, PEFile> loaded=new Dictionary<string, PEFile>(StringComparer.OrdinalIgnoreCase);
        readonly string framework=Path.GetDirectoryName(typeof(object).Assembly.Location);
        public void Add(byte[] raw) {
            try {
                var source=new PEFile("Related.dll",new MemoryStream(raw,false),PEStreamOptions.PrefetchEntireImage);
                if(source.Name==null||!loaded.TryAdd(source.Name,source))source.Dispose();
            } catch (BadImageFormatException) { }
        }
        public MetadataFile Resolve(IAssemblyReference reference) {
            string name=reference.Name;
            if(loaded.TryGetValue(name,out var result))return result;
            if(framework==null||name.Length>128||!name.All(c=>char.IsAsciiLetterOrDigit(c)||c=='.'||c=='_'))return null;
            if(name=="mscorlib")name="System.Private.CoreLib";
            if(name!="netstandard"&&name!="System"&&!name.StartsWith("System.",StringComparison.Ordinal))return null;
            if(loaded.TryGetValue(name,out result))return result;
            string file=Path.Combine(framework,name+".dll");
            if(!File.Exists(file))return null;
            return loaded[name]=new PEFile(file,PEStreamOptions.PrefetchMetadata);
        }
        public MetadataFile ResolveModule(MetadataFile mainModule,string moduleName)=>null;
        public Task<MetadataFile> ResolveAsync(IAssemblyReference reference)=>Task.FromResult(Resolve(reference));
        public Task<MetadataFile> ResolveModuleAsync(MetadataFile mainModule,string moduleName)=>Task.FromResult<MetadataFile>(null);
        public void Dispose(){foreach(var item in loaded.Values)item.Dispose();}
    }
    public static class Engine {
        public static byte[] Run(byte[] data, int operation) {
            try {
                using var resolver=new LocalOnly();
                if(operation==2){
                    using var packet=new BinaryReader(new MemoryStream(data,false));
                    byte[] Part(){
                        int n=System.Net.IPAddress.NetworkToHostOrder(packet.ReadInt32());
                        if(n<1||n>packet.BaseStream.Length-packet.BaseStream.Position)throw new InvalidDataException();
                        return packet.ReadBytes(n);
                    }
                    data=Part();
                    while(packet.BaseStream.Position<packet.BaseStream.Length)resolver.Add(Part());
                }
                using var stream = new MemoryStream(data, writable:false);
                using var file = new PEFile("Selected.dll",stream,PEStreamOptions.PrefetchEntireImage);
                if (file.Reader.PEHeaders.CorHeader == null) throw new BadImageFormatException();
                if(operation==3){
                    var md=file.Metadata;
                    var refs=md.AssemblyReferences.Select(h=>md.GetString(md.GetAssemblyReference(h).Name))
                        .Where(n=>n.Length>0&&n.Length<256&&n.IndexOfAny(new char[]{'\r','\n','/','\\'})<0);
                    return Encoding.UTF8.GetBytes("+\n"+string.Join("\n",refs.Select(n=>n+".dll")));
                }
                if(operation==1)return Encoding.UTF8.GetBytes("+"+new Signatures().Read(file.Metadata));
                var settings = new DecompilerSettings {
                    ThrowOnAssemblyResolveErrors=false, UseDebugSymbols=false, ShowXmlDocumentation=false
                };
                var reader = new CSharpDecompiler(file,resolver,settings);
                using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(120));
                reader.CancellationToken=timeout.Token;
                var result=reader.DecompileWholeModuleAsString();
                if (result.Length>12*1024*1024) throw new InvalidDataException("C# > 12M");
                return Encoding.UTF8.GetBytes("+"+result);
            } catch (Exception e) {
                return Encoding.UTF8.GetBytes("-"+e.GetType().Name+" "+e.Message.Substring(0,Math.Min(e.Message.Length,300)));
            }
        }
    }
}
