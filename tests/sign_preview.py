"""Sign two already assembled APKs with one supplied identity. Never store the key in the tree."""
import argparse, hashlib, os, re, shutil, subprocess, tempfile
from pathlib import Path
CERT="ceebbc81a2e6a6d4fa3c3a9fd03e486042d7225ce208fe914b2f0871e4f8bcaf"
def check_signer(text,expected):
    certs=re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$",text,re.M)
    if [s.lower() for s in certs]!=[expected.lower()]:
        raise ValueError("Unexpected signing certificate")
    for version in ("v2","v3"):
        if not re.search(r"Verified using "+version+r" scheme .*: true",text):
            raise ValueError("Missing "+version+" signature")
def verify(file,cert=CERT):
    subprocess.run(["zipalign","-c","4",file],check=True)
    text=subprocess.check_output(["apksigner","verify","--verbose","--print-certs",file],text=True)
    check_signer(text,cert)
def main():
    p=argparse.ArgumentParser()
    p.add_argument("arm64",type=Path)
    p.add_argument("universal",type=Path)
    p.add_argument("--verify-only",action="store_true")
    p.add_argument("--dest",type=Path)
    p.add_argument("--certificate",default=CERT)
    a=p.parse_args()
    if not re.fullmatch("[a-fA-F0-9]{64}",a.certificate):p.error("Pass certificate SHA-256 as 64 hex digits")
    if a.verify_only:
        for file in [a.arm64,a.universal]:verify(file,a.certificate)
        print("Both signatures and alignments verified")
        return
    if not a.dest or a.dest.exists():p.error("Choose a new directory for --dest")
    key=Path(os.environ["ATLAS_SIGNING_STORE"]).resolve(strict=True)
    root=Path(__file__).resolve().parents[1]
    if key.is_relative_to(root):p.error("Store signing keys outside the checkout")
    if not os.environ.get("ATLAS_SIGNING_PASSWORD"):p.error("Set ATLAS_SIGNING_PASSWORD")
    with tempfile.TemporaryDirectory(dir=a.dest.parent) as scratch:
        base=Path(scratch)
        results=base/"ready";results.mkdir()
        sums=[]
        for source,variant in [(a.arm64,"arm64-v8a"),(a.universal,"universal")]:
            out=results/("Atlas-One-"+variant+".apk")
            aligned=base/"aligned.apk"
            subprocess.run(["zipalign","-f","4",source,aligned],check=True)
            command=["apksigner","sign","--ks",key,"--ks-pass","env:ATLAS_SIGNING_PASSWORD","--v4-signing-enabled","false"]
            if os.environ.get("ATLAS_SIGNING_ALIAS"):command+=["--ks-key-alias",os.environ["ATLAS_SIGNING_ALIAS"]]
            if os.environ.get("ATLAS_KEY_PASSWORD"):command+=["--key-pass","env:ATLAS_KEY_PASSWORD"]
            subprocess.run(command+["--out",out,aligned],check=True)
            verify(out,a.certificate)
            with out.open('rb') as f:sums.append(hashlib.file_digest(f,"sha256").hexdigest()+"  "+out.name)
        (results/"SHA256SUMS.txt").write_text("\n".join(sums)+"\n")
        results.rename(a.dest)
if __name__=="__main__":main()
