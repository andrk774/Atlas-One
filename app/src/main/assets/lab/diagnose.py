"""Run on the computer to check: python -I diagnose.py machine.json
Uses locally installed commands from PATH, no package installation or model download.
"""
import argparse,json,os,platform,shutil,subprocess,sys

def probe(program,arguments):
    exe=shutil.which(program)
    if not exe:return {"state":"not_found"}
    env=dict(os.environ,DOTNET_CLI_TELEMETRY_OPTOUT="1",DOTNET_NOLOGO="1",DOTNET_CLI_WORKLOAD_UPDATE_NOTIFY_DISABLE="1")
    try:
        task=subprocess.run([exe]+arguments,stdin=subprocess.DEVNULL,capture_output=True,
           timeout=25,encoding="utf8",errors="replace",env=env)
        if task.returncode!=0:
            return {"state":"failed","exit":task.returncode}
        return {"state":"ok","details":(task.stdout+" "+task.stderr).strip()[:1500]}
    except subprocess.TimeoutExpired:return {"state":"timeout"}
    except OSError as ex:return {"state":"error","reason":type(ex).__name__}

def system_report():
    torch_code="""import importlib.util,json
if importlib.util.find_spec('torch') is None:
    print(json.dumps(dict(installed=False)))
else:
    import torch
    print(json.dumps(dict(installed=True,version=str(torch.__version__),compiled_cuda=torch.version.cuda,
       cuda_available=torch.cuda.is_available(),gpu_count=torch.cuda.device_count())))
"""
    torch=probe(sys.executable,["-I","-c",torch_code])
    if torch["state"]=="ok":
        try:
            fields=json.loads(torch["details"].splitlines()[0])
            if not fields["installed"]: torch={"state":"not_found"}
            else:torch={"state":"ok","details":fields}
        except (KeyError,ValueError,IndexError):torch={"state":"unknown"}
    return {"schema":"atlas.diagnostics.1","system":platform.system()+" "+platform.machine(),
      "checks":{
        "NVIDIA GPU":probe("nvidia-smi",["--query-gpu=name,driver_version,memory.total","--format=csv,noheader"]),
        "CUDA Toolkit":probe("nvcc",["--version"]),
        "PyTorch":torch,
        "llama.cpp":probe("llama-cli",["--version"]),
        ".NET SDK":probe("dotnet",["--version"]),
        ".NET runtimes":probe("dotnet",["--list-runtimes"])
      }}
if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__);cli.add_argument("output")
    args=cli.parse_args()
    result=system_report()
    for k,v in result["checks"].items():
        if k==".NET runtimes" and "details" in v:
            v["details"]="\n".join(line.split(" [")[0] for line in v["details"].splitlines())
        print(k,v["state"])
    with open(args.output,"x",encoding="utf8") as f:json.dump(result,f,indent=2,ensure_ascii=False)
