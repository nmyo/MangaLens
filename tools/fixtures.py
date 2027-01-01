from pathlib import Path
from tokenizers import Tokenizer

model = Tokenizer.from_file('app/build/generated/offlineAssets/models/sakura/tokenizer.json')
Path('build').mkdir(exist_ok=True)
with open('build/fixtures.tsv', 'w', encoding='utf8') as output:
    for text in ['今日はいい天気ですね。', 'こんにちは！', 'ガラス 123 ABC', '待って……！🌸', '本当？  そうだよ。']:
        ids = model.encode(text + '<eos>').ids
        print(text, ','.join(map(str, ids)), sep='\t', file=output)
