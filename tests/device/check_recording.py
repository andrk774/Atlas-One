"""Offline verification of one MP4 exported by Kadr. Requires ffmpeg and ffprobe."""
import argparse
import json
from pathlib import Path
import subprocess


def verify(path, expect_audio):
    if not path.is_file():
        raise ValueError('Нет файла')
    options = ['-v','error','-protocol_whitelist','file','-f','mov','-i',str(path.resolve())]
    raw = subprocess.check_output(['ffprobe', *options, '-show_entries',
             'stream=codec_type,codec_name,duration,start_time,width,height,sample_rate,channels,nb_frames',
             '-of','json'], timeout=60)
    tracks = json.loads(raw)['streams']
    video = next((s for s in tracks if s['codec_type']=='video'), None)
    audio = next((s for s in tracks if s['codec_type']=='audio'), None)
    issues = []
    if not video or float(video.get('duration', 0)) <= 0:
        raise ValueError('Нет видео или длительности')
    subprocess.run(['ffmpeg','-nostdin','-xerror', *options, '-map','0:v:0','-map','0:a:0?',
                    '-f','null','-'], check=True)
    result = dict(video=video, audio=audio, issues=issues)
    if int(video.get('nb_frames',0)) < 5:
        issues.append('Недостаточно кадров для оценки плавности')
    if expect_audio and audio is None:
        issues.append('Нет запрошенной звуковой дорожки')
    if audio is not None:
        start = (float(audio['start_time']) - float(video['start_time']))*1000
        end = start + (float(audio['duration']) - float(video['duration']))*1000
        result.update(start_delta_ms=round(start,2), end_delta_ms=round(end,2))
        if abs(start)>100 or abs(end)>300 or float(audio['duration'])<=0:
            issues.append('Проверьте начало и конец дорожек')
    result['scope']='Временные метки и декодирование. Для проверки синхронности содержания нужна видимая и слышимая метка.'
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('file',type=Path)
    parser.add_argument('--audio', action='store_true', help='Require audio')
    args = parser.parse_args()
    try:
        summary = verify(args.file, args.audio)
    except (OSError, subprocess.SubprocessError, ValueError, KeyError) as exc:
        parser.exit(2, 'Не удалось проверить MP4 (' + str(exc) + ')\n')
    print(json.dumps(summary, indent=2, ensure_ascii=False))
    raise SystemExit(1 if summary['issues'] else 0)
