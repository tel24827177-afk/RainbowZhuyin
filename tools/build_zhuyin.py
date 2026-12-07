"""Build offline index from pinned McBopomofo data; retain its MIT license."""
import pathlib, re, sys, shutil
from collections import defaultdict
src=pathlib.Path(sys.argv[1])
dest=pathlib.Path(sys.argv[2])
dest.mkdir(parents=True, exist_ok=True)
data=src/"Source/Data"
tone="ˊˇˋ˙"
valid=re.compile(r"[ㄅ-ㄩ]+[ˊˇˋ˙]?")
han=re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\U00020000-\U000323af]+")
freq={}
for line in (data/"phrase.occ").read_text(encoding="utf-8").splitlines():
    f=line.split()
    if len(f)==2:
        try: freq[f[0]]=int(f[1])
        except ValueError: pass
index=defaultdict(dict)
next_words=defaultdict(dict)
def put(key, word, rank):
    old=index[key].get(word)
    if old is None or rank>old: index[key][word]=rank
def bare(s): return s.rstrip(tone)
def add(word, syllables, order):
    if not han.fullmatch(word) or not 1<=len(word)<=4 or len(word)!=len(syllables): return
    if not all(valid.fullmatch(s) for s in syllables): return
    rank=(freq.get(word,0),-order)
    if len(word)>1:
        for i in range(1,len(word)):
            prefix,suffix=word[:i],word[i:]
            previous=next_words[prefix].get(suffix)
            if previous is None or rank>previous: next_words[prefix][suffix]=rank
    # Exact and optionally omitted tones. No unverified reading is generated.
    keys={""}
    for syllable in syllables:
        keys={a+b for a in keys for b in (syllable,bare(syllable))}
    for key in keys: put(key,word,rank)
    if len(syllables)==1:
        plain=bare(syllables[0])
        for n in range(1,len(plain)): put("~"+plain[:n],word,rank)
for n,line in enumerate((data/"BPMFBase.txt").read_text(encoding="utf-8").splitlines()):
    f=line.split()
    if len(f)>=2: add(f[0], [f[1]], n)
for n,line in enumerate((data/"BPMFMappings.txt").read_text(encoding="utf-8").splitlines()):
    f=line.split()
    if len(f)>=3: add(f[0], f[1:], n+100000)
# Keep bounded candidate lists; exact readings win over prefix fallback.
assert len(index)>1000
for key, word in [("ㄋㄧˇ","你"),("ㄏㄠˇ","好"),("ㄅㄚ","八"),("ㄋㄧˇㄏㄠˇ","你好")]:
    assert word in index[key], (key,word)
with (dest/"zhuyin.tsv").open("w",encoding="utf-8",newline="\n") as out:
    for key,words in sorted(index.items()):
        top=sorted(words,key=lambda w:words[w],reverse=True)[:80]
        out.write(key+"\t"+"\t".join(top)+"\n")
# The prediction index is generated once at build time, not from private user text.
# Include frequency-only common phrases that have no matching reading entry.
for word,count in freq.items():
    if 2<=len(word)<=4 and han.fullmatch(word):
        rank=(count,-200000)
        for i in range(1,len(word)):
            prefix,suffix=word[:i],word[i:]
            previous=next_words[prefix].get(suffix)
            if previous is None or rank>previous: next_words[prefix][suffix]=rank
assert len(next_words)>1000
assert "好" in next_words["你"]
with (dest/"zhuyin_next.tsv").open("w",encoding="utf-8",newline="\n") as out:
    for prefix,words in sorted(next_words.items()):
        top=sorted(words,key=lambda w:(words[w],w),reverse=True)[:16]
        out.write(prefix+"\t"+"\t".join(top)+"\n")
print("Chinese prediction index:",len(next_words),"prefixes")
shutil.copyfile(src/"LICENSE.txt",dest/"McBopomofo-LICENSE.txt")
print("Zhuyin index:",len(index),"readings")
