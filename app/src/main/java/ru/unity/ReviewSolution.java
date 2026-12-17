package ru.unity;

// Fixed project definitions. No paths from the input are interpolated in MSBuild.
final class ReviewSolution {
    static final String PROJECT=
        "<Project Sdk=\"Microsoft.NET.Sdk\">\n"+
        "  <PropertyGroup>\n"+
        "    <TargetFramework>net8.0</TargetFramework>\n"+
        "    <OutputType>Exe</OutputType>\n"+
        "    <EnableDefaultItems>false</EnableDefaultItems>\n"+
        "    <GenerateAssemblyInfo>false</GenerateAssemblyInfo>\n"+
        "    <CheckForOverflowUnderflow>true</CheckForOverflowUnderflow>\n"+
        "  </PropertyGroup>\n"+
        "  <ItemGroup>\n"+
        "    <Compile Include=\"AtlasCheck.cs\"/>\n"+
        "    <Compile Include=\"../Analysis/ARM64/Module*.cs\" Link=\"Estimates/%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"../Analysis/Contracts/*.cs\" Link=\"Contracts/%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"../Analysis/IL2CPP/**/*.txt\" Link=\"Metadata/%(RecursiveDir)%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"../Analysis/ILSpy/*.cs\" Link=\"Mono/%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"../Analysis/Basic/*.cs\" Link=\"Basic/%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"../UnityProject/**/*.cs\" Link=\"Originals/%(RecursiveDir)%(Filename)%(Extension)\"/>\n"+
        "    <None Include=\"Checks.tsv\"/>\n"+
        "  </ItemGroup>\n"+
        "</Project>\n";
    static final String SLN=
        "Microsoft Visual Studio Solution File, Format Version 12.00\r\n"+
        "# Visual Studio Version 17\r\n"+
        "Project(\"{FAE04EC0-301F-11D3-BF4B-00C04F79EFBC}\") = \"Atlas.Review\", \"Atlas.Review.csproj\", \"{61EE7382-C395-46B7-A177-55B4729325EB}\"\r\n"+
        "EndProject\r\n"+
        "Global\r\n"+
        "\tGlobalSection(SolutionConfigurationPlatforms) = preSolution\r\n"+
        "\t\tDebug|Any CPU = Debug|Any CPU\r\n"+
        "\t\tRelease|Any CPU = Release|Any CPU\r\n"+
        "\tEndGlobalSection\r\n"+
        "\tGlobalSection(ProjectConfigurationPlatforms) = postSolution\r\n"+
        "\t\t{61EE7382-C395-46B7-A177-55B4729325EB}.Debug|Any CPU.ActiveCfg = Debug|Any CPU\r\n"+
        "\t\t{61EE7382-C395-46B7-A177-55B4729325EB}.Debug|Any CPU.Build.0 = Debug|Any CPU\r\n"+
        "\t\t{61EE7382-C395-46B7-A177-55B4729325EB}.Release|Any CPU.ActiveCfg = Release|Any CPU\r\n"+
        "\t\t{61EE7382-C395-46B7-A177-55B4729325EB}.Release|Any CPU.Build.0 = Release|Any CPU\r\n"+
        "\tEndGlobalSection\r\n"+
        "EndGlobal\r\n";
    static final String RUN=
        "// Atlas One: only reconstructed integer methods from this project can run.\n"+
        "using System;\n"+
        "using System.Collections.Generic;\n"+
        "using System.IO;\n"+
        "using System.Reflection;\n"+
        "class AtlasCheck {\n"+
        "    static int Main(string[] args) {\n"+
        "        if (args.Length!=1) {\n"+
        "            Console.Error.WriteLine(\"Supply a TSV file: ModuleN.Method, expected int, then integer arguments\");\n"+
        "            return 2;\n"+
        "        }\n"+
        "        var map = new Dictionary<string,MethodInfo>();\n"+
        "        foreach (var type in typeof(AtlasCheck).Assembly.GetTypes()) {\n"+
        "            if (type.Namespace!=\"AtlasEstimates\") continue;\n"+
        "            foreach (var m in type.GetMethods(BindingFlags.Public|BindingFlags.Static|BindingFlags.DeclaredOnly))\n"+
        "                if (m.ReturnType==typeof(int)) map.Add(type.Name+\".\"+m.Name,m);\n"+
        "        }\n"+
        "        int count=0, errors=0, lineNo=0;\n"+
        "        foreach (string line in File.ReadLines(args[0])) {\n"+
        "            lineNo++;\n"+
        "            if (line.StartsWith(\"#\")||line.Trim().Length==0) continue;\n"+
        "            string[] row=line.Split('\\t');\n"+
        "            MethodInfo method;\n"+
        "            int expected;\n"+
        "            if (row.Length<2 || !map.TryGetValue(row[0], out method) ||\n"+
        "                method.GetParameters().Length!=row.Length-2 || !int.TryParse(row[1],out expected)) {\n"+
        "                Console.Error.WriteLine(\"Invalid test at line \"+lineNo);\n"+
        "                return 2;\n"+
        "            }\n"+
        "            var inputs = new object[row.Length-2];\n"+
        "            for(int i=0;i<inputs.Length;i++) {\n"+
        "                int value;\n"+
        "                if (!int.TryParse(row[i+2],out value)) return 2;\n"+
        "                inputs[i]=value;\n"+
        "            }\n"+
        "            count++;\n"+
        "            int actual=(int)method.Invoke(null,inputs);\n"+
        "            if(actual!=expected){\n"+
        "                errors++;\n"+
        "                Console.Error.WriteLine(row[0]+\" line \"+lineNo+\": expected \"+expected+\", got \"+actual);\n"+
        "            }\n"+
        "        }\n"+
        "        Console.WriteLine(\"Compared \"+count+\", mismatches \"+errors);\n"+
        "        return count==0?2:errors==0?0:1;\n"+
        "    }\n"+
        "}\n";
}
