import gzip,sys
KEY=b"manhwa-translator-ft"
raw=open(sys.argv[1],'rb').read()
open(sys.argv[2],'wb').write(gzip.decompress(bytes(b^KEY[i%len(KEY)] for i,b in enumerate(raw))))
