import zlib,struct,math
S=256; rows=[]
for y in range(S):
    row=bytearray([0])
    for x in range(S):
        dx,dy=x-127.5,y-127.5; r=math.hypot(dx,dy)
        if r<34: c=(255,207,92,255)
        elif 58<r<76 or 96<r<110: c=(255,178,36,255)
        elif r<122: c=(11,13,16,255)
        else: c=(0,0,0,0)
        row+=bytes(c)
    rows.append(bytes(row))
def chunk(t,d): return struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)&0xffffffff)
png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',S,S,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows)))+chunk(b'IEND',b'')
ico=struct.pack('<HHH',0,1,1)+struct.pack('<BBBBHHII',0,0,0,0,1,32,len(png),22)+png
open('piloto-pc.ico','wb').write(ico); print(len(ico))
