// AudioWorklet: microphone -> 16 kHz mono chunks of 100 ms.
class Recorder extends AudioWorkletProcessor {
  constructor() {
    super();
    this.ratio = sampleRate / 16000; // 1 when the browser gave us a 16 kHz context
    this.chunk = new Float32Array(1600);
    this.n = this.sum = this.count = this.at = 0;
    this.port.onmessage = () => { this.send(); this.port.postMessage(null); }; // flush, then confirm
  }
  send() {
    if (this.n) this.port.postMessage(this.chunk.slice(0, this.n));
    this.n = 0;
  }
  process([input]) {
    for (const x of input[0] ?? []) {
      // ponytail: box-filter resampling, only used where a 16 kHz context is refused (Firefox)
      this.sum += x;
      this.count++;
      if (++this.at >= this.ratio) {
        this.at -= this.ratio;
        this.chunk[this.n++] = this.sum / this.count;
        this.sum = this.count = 0;
        if (this.n === this.chunk.length) this.send();
      }
    }
    return true;
  }
}
registerProcessor('recorder', Recorder);
