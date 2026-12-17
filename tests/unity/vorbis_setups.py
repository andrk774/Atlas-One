"""Generate a lookup of Vorbis setup packets by CRC, using the system's libvorbis.
The output contains codec headers only. No game files are required."""
import ctypes as c, gzip, struct, zlib, sys
class Packet(c.Structure):
    _fields_=[("ptr",c.c_void_p),("length",c.c_long),("bos",c.c_long),("eos",c.c_long),
              ("position",c.c_int64),("serial",c.c_int64)]
v=c.CDLL("libvorbis.so.0")
enc=c.CDLL("libvorbisenc.so.2")
def headers(ch,rate,quality):
    info,state,comment=(c.create_string_buffer(4096) for _ in range(3))
    v.vorbis_info_init(info)
    v.vorbis_comment_init(comment)
    try:
        if enc.vorbis_encode_init_vbr(info,c.c_long(ch),c.c_long(rate),c.c_float(quality)):return
        if v.vorbis_analysis_init(state,info):return
        try:
            a,b,d=Packet(),Packet(),Packet()
            assert not v.vorbis_analysis_headerout(state,comment,c.byref(a),c.byref(b),c.byref(d))
            return c.string_at(a.ptr,a.length)[28], c.string_at(d.ptr,d.length)
        finally:v.vorbis_dsp_clear(state)
    finally:
        v.vorbis_comment_clear(comment)
        v.vorbis_info_clear(info)
if __name__=='__main__':
    table={}
    for ch in [1,2]:
        for rate in [44100,48000,32000,24000,22050,16000,11025,11000,8000,96000]:
            for k in range(101):
                pair=headers(ch,rate,-.1+k*.011)
                if pair:
                    bs,setup=pair
                    crc=zlib.crc32(setup)
                    assert table.setdefault(crc,(bs,setup))==(bs,setup)
    data=b''.join(struct.pack('>IBH',key,bs,len(s))+s for key,(bs,s) in sorted(table.items()))
    open(sys.argv[1],'wb').write(gzip.compress(data,mtime=0))
    print(len(table),'setup packets')
