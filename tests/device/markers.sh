#!/bin/bash
set -eu
dest=$1
offset=$2
ffmpeg -threads 1 -loglevel error -nostdin -n -f lavfi -i "color=black:s=160x120:r=25:d=6,drawbox=x=0:y=0:w=iw:h=ih:c=white:t=fill:enable='between(t,1,1.2)+between(t,5,5.2)'" -f lavfi -i "aevalsrc=if(between(t-$offset\,1\,1.2)+between(t-$offset\,5\,5.2)\,0.35*sin(2*PI*880*t)\,0):s=48000:d=6" -c:v libx264 -threads 1 -pix_fmt yuv420p -c:a aac "$dest"
