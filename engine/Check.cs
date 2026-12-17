using System;
using System.IO;
using System.Text;
class Check {
    public static int Main(string[] args) {
        var data=Atlas.Engine.Run(File.ReadAllBytes(args[0]),args.Length>1?1:0);
        if(data[0]!='+'){Console.Error.WriteLine(Encoding.UTF8.GetString(data));return 1;}
        Console.Write(Encoding.UTF8.GetString(data,1,data.Length-1));
        return 0;
    }
}
