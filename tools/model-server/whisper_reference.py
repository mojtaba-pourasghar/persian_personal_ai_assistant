"""Reference greedy decoder over the exported ONNX files (the Kotlin port mirrors this exactly)."""
import json, numpy as np, onnxruntime as ort, base64
class OrtWhisper:
    def __init__(self, d):
        so=ort.SessionOptions(); so.intra_op_num_threads=4
        self.enc=ort.InferenceSession(f"{d}/encoder.onnx",so); self.dec=ort.InferenceSession(f"{d}/decoder.onnx",so)
        self.cfg=json.load(open(f"{d}/whisper.json"))
        self.mel=np.fromfile(f"{d}/mel_filters.bin",dtype='<f4').reshape(80,201)
        self.tokens=[base64.b64decode(l.strip()) for l in open(f"{d}/tokens.txt")]
        self.pnames=[i.name for i in self.dec.get_inputs() if i.name.startswith('past_key_values')]
    def features(self,a):
        a=np.pad(a.astype(np.float32),(0,max(0,480000-len(a))))[:480000]
        win=(0.5-0.5*np.cos(2*np.pi*np.arange(400)/400)).astype(np.float32)
        p=np.pad(a,(200,200),mode='reflect')
        frames=np.lib.stride_tricks.sliding_window_view(p,400)[::160][:3000]
        spec=np.abs(np.fft.rfft(frames*win,axis=1))**2
        m=np.log10(np.maximum(self.mel@spec.T,1e-10))
        m=np.maximum(m,m.max()-8.0); return ((m+4)/4).astype(np.float32)[None]
    def transcribe(self,a,max_tokens=96):
        c=self.cfg; h=self.enc.run(None,{'input_features':self.features(a)})[0]
        ids=[c['sot'],c['lang'],c['transcribe'],c['notimestamps']]
        L=c['layers']; H=c['heads']; D=c['head_dim']
        past={n:np.zeros((1,H,0,D),np.float32) for n in self.pnames}
        out=[]; inp=np.array([ids],np.int64); suppress=set(c['suppress'])
        for step in range(max_tokens):
            feeds={'input_ids':inp,'encoder_hidden_states':h,'use_cache_branch':np.array([step>0])}
            feeds.update(past)
            res=self.dec.run(None,feeds); names=[o.name for o in self.dec.get_outputs()]
            logits=res[0][0,-1].copy()
            logits[list(suppress)]=-np.inf; logits[c['timestamp_begin']:]=-np.inf
            if step==0: logits[c['begin_suppress']]=-np.inf
            t=int(logits.argmax())
            for n,v in zip(names[1:],res[1:]):
                k=n.replace('present','past_key_values')
                if step>0 and '.encoder.' in k: continue
                past[k]=v
            if t==c['eot']: break
            out.append(t); inp=np.array([[t]],np.int64)
        return b''.join(self.tokens[i] for i in out).decode('utf-8','replace').strip()
