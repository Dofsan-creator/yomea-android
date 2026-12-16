"""Fail closed before installing or distributing an APK with damaged dex files."""
import hashlib,sys,zipfile,zlib
def verify(path):
    with zipfile.ZipFile(path) as z:
        files=[n for n in z.namelist() if n.endswith('.dex')]
        if 'classes.dex' not in files:raise ValueError('Missing classes.dex')
        for name in files:
            d=z.read(name)
            if d[8:12]!=zlib.adler32(d[12:]).to_bytes(4,'little') or d[12:32]!=hashlib.sha1(d[32:]).digest() or int.from_bytes(d[32:36],'little')!=len(d):
                raise ValueError(f'{path} {name}: invalid DEX')
        print(path,len(files),'DEX OK')
for path in sys.argv[1:]:verify(path)
