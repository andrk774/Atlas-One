"""Independent check of the synthetic captures produced by RelayCheck. Requires scapy."""
import sys
from scapy.utils import rdpcap
from scapy.layers.inet import IP, TCP, UDP
captures = [rdpcap(sys.argv[1]+suffix) for suffix in ('.pcap', '.pcapng')]
for rows in captures:
    assert len(rows) == 12
    assert sum(TCP in p for p in rows) == 9
    assert sum(UDP in p for p in rows) == 3
    for p in rows:
        expected = bytes(p)
        del p[IP].chksum
        del p[UDP if UDP in p else TCP].chksum
        assert bytes(p) == expected
assert [(p.time, bytes(p)) for p in captures[0]] == [(p.time, bytes(p)) for p in captures[1]]
print("Scapy verified PCAP and PCAPNG: 12 packets each, identical timestamps, IP/TCP/UDP checksums OK")
