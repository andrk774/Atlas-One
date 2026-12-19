#!/bin/bash
set -eu
# A 30-minute synthetic reference, 25 fps. Two flashes and two tones.
ffmpeg -threads 1 -loglevel error -nostdin -n -f lavfi -i "color=black:s=96x64:r=25:d=1800,drawbox=x=0:y=0:w=iw:h=ih:c=white:t=fill:enable='between(t,1,1.2)+between(t,1798,1798.2)'" -f lavfi -i "aevalsrc=if(between(t\,1\,1.2)+between(t\,1798\,1798.2)\,0.35*sin(2*PI*880*t)\,0):s=8000:d=1800" -c:v libx264 -threads 1 -preset ultrafast -pix_fmt yuv420p -c:a aac "$1"
