"""Pakuje APK do formatu .epk (v2) dla Infiniti App Garage.

Format na podstawie tools/epk_tool.py z bugjosh/appgarage-dash (MIT,
third_party/LICENSE-appgarage-dash.txt). Uzywa tylko publicznego certyfikatu.
"""
import os
import struct
from pathlib import Path

from cryptography.hazmat.primitives import padding as sympad
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
from cryptography.x509 import load_pem_x509_certificate

IV = bytes.fromhex("0123456789abcdef") + bytes(8)


def build(apk, out, cert):
    apk, out = Path(apk), Path(out)
    pub = load_pem_x509_certificate(Path(cert).read_bytes()).public_key()
    dk = os.urandom(10).hex().encode()            # 20 bajtow ASCII
    wrapped = pub.encrypt(dk, padding.PKCS1v15())
    p = sympad.PKCS7(128).padder()
    plain = p.update(apk.read_bytes()) + p.finalize()
    e = Cipher(algorithms.AES(dk.ljust(32, b"\0")), modes.CBC(IV)).encryptor()
    ct = e.update(plain) + e.finalize()
    name = apk.name.encode("ascii")
    out.write_bytes(b".epk" + struct.pack(">HHHH", 2, 2, 1, len(wrapped)) + wrapped.ljust(256, b"\0")
                    + name.ljust(128, b"\0") + struct.pack(">i", len(ct)) + ct)
    return dk


def verify(epk, apk, dk):
    """Odczytuje wlasny plik z powrotem (klucz znany z build) i porownuje z APK."""
    b = Path(epk).read_bytes()
    assert b[:4] == b".epk" and struct.unpack(">HHHH", b[4:12]) == (2, 2, 1, 128)
    (n,) = struct.unpack(">i", b[396:400])
    assert len(b) == 400 + n
    d = Cipher(algorithms.AES(dk.ljust(32, b"\0")), modes.CBC(IV)).decryptor()
    u = sympad.PKCS7(128).unpadder()
    plain = u.update(d.update(b[400:]) + d.finalize()) + u.finalize()
    assert plain == Path(apk).read_bytes()
