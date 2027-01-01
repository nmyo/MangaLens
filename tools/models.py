"""Fetch pinned model files or verify the exact bytes inside a built APK."""
import struct
import hashlib
import json
import subprocess
import sys
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED

ROOT = Path(__file__).resolve().parents[1] / 'app/build/generated/offlineAssets/models'
SOURCES = {
    'sakura': 'telecomadm1145/NanoSakura-0.3B-Onnx/resolve/a46f2ed2dd1b8a601f0d8f5cb381804e745fae72',
    'ocr': 'neavo/PP-OCRv6-Manga/resolve/851eb0e498007ca66420b410e102f5107416b8f6',
}
FILES = {
    'sakura/i8/config.json': (285, '563fdf20fa548271815f37d5cd9a335e26cb3e49a7aa00d976b582a230ef828b'),
    'sakura/i8/cross_kv.onnx': (14243628, '1dac4a88a9b43c346a07810fa60f5cd8d8f9ab1c81cee55d8d96bf7415b3b7b7'),
    'sakura/i8/decoder_step.onnx': (110929406, '802ce8c28dc01cbfd5ad72f628b46cc83208f4bab02f34586c449e93403b092e'),
    'sakura/i8/encoder.onnx': (165539887, '985b9765ae200b3bf012074904e6317a06965e9d593d5394530a331c3c05aac4'),
    'sakura/tokenizer.json': (5501007, '8cb01fbff721c47daa66f433080b18b3ec7c866630da7dcc72ef3f4d14d25c3c'),
    'ocr/det/manga_det.onnx': (1816958, '97c434ae8deaad83513fb132b605d5085a3af8ffac2cb15e2aa096815c206172'),
    'ocr/rec/manga_rec.onnx': (21334702, '5288bd221a9a047c6b7d1ff56bb98de8c875fb613df98ebe8754946448bda540'),
    'ocr/ppocrv6_dict.txt': (76327, '4f0f8971ecb95e3a4d278985d6eaac154413e81fda0b4c941db17389580e9e9b'),
    'ocr/LICENSE': (11358, 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30'),
}
INDEX = json.dumps({k: v[1] for k, v in FILES.items()}, indent=2).encode()


def valid(path, size, digest):
    if not path.is_file() or path.stat().st_size != size:
        return False
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest() == digest


def tokenizer_table():
    config = json.loads((ROOT / 'sakura/i8/config.json').read_bytes())
    expected = dict(dec_layers=12, conv_kernel=4, conv_dim=1792, n_ssm_heads=24,
                    d_state=128, ssm_head_dim=64, bos_token_id=1, eos_token_id=2)
    if not expected.items() <= config.items():
        raise ValueError('Unsupported decoder layout')
    model = json.loads((ROOT / 'sakura/tokenizer.json').read_bytes())['model']
    vocab = model['vocab']
    direct = [*range(33, 127), *range(161, 173), *range(174, 256)]
    inverse = {chr(i): i for i in direct}
    inverse.update({chr(256 + n): i for n, i in enumerate(i for i in range(256) if i not in direct)})
    data = bytearray()
    for piece in sorted(vocab, key=vocab.get):
        raw = bytes(inverse[c] for c in piece)
        data.append(len(raw))
        data.extend(raw)
    data.extend(struct.pack('>I', len(model['merges'])))
    for a, b in model['merges']:
        data.extend(struct.pack('>HHH', vocab[a], vocab[b], vocab[a+b]))
    return data


def prepare():
    for name, expected in FILES.items():
        dest = ROOT / name
        if valid(dest, *expected):
            continue
        group, filename = name.split('/', 1)
        url = f'https://huggingface.co/{SOURCES[group]}/{filename}'
        dest.parent.mkdir(parents=True, exist_ok=True)
        temp = dest.with_suffix(dest.suffix + '.part')
        print('Downloading', name, flush=True)
        subprocess.run(['curl', '-fsSL', '--retry', '4', '--retry-all-errors',
                        '--max-time', '240', '-o', str(temp), url], check=True)
        if not valid(temp, *expected):
            raise ValueError(f'Invalid size or SHA-256: {name}')
        temp.replace(dest)
    (ROOT / 'sakura/tokens.bin').write_bytes(tokenizer_table())
    (ROOT / 'index.json').write_bytes(INDEX)


def verify(apk):
    with ZipFile(apk) as archive:
        prefix = 'assets/models/'
        if archive.read(prefix + 'sakura/tokens.bin') != tokenizer_table():
            raise ValueError('Invalid compiled tokenizer')
        if archive.read(prefix + 'index.json') != INDEX:
            raise ValueError('Wrong model manifest')
        for name, (size, digest) in FILES.items():
            info = archive.getinfo(prefix + name)
            if name.endswith('.onnx') and info.compress_type != ZIP_STORED:
                raise ValueError(f'Compressed ONNX: {name}')
            with archive.open(info) as stream:
                if info.file_size != size or hashlib.file_digest(stream, 'sha256').hexdigest() != digest:
                    raise ValueError(f'Bad APK asset: {name}')
            print('Verified', name, size)


if __name__ == '__main__':
    if len(sys.argv) == 1:
        prepare()
    else:
        verify(sys.argv[1])
