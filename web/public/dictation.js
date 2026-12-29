// One recording at a time: microphone -> worklet -> worker. The browser version of Dictation.kt.
import { Transcript } from './logic.js';

let worker;
let current;

export function unload() {
  worker?.terminate();
  worker = undefined;
}

export function stop() {
  current?.stop();
}

/** Resolves with the final transcript. */
export function run(config, { onReady, onLevel, onText }) {
  let context;
  try {
    context = new AudioContext({ sampleRate: 16000 });
  } catch {
    context = new AudioContext();
  }
  let stream, node, stopped = false, ready = false;
  let transcript = new Transcript();
  worker ??= new Worker('worker.js', { type: 'module' });

  return new Promise((resolve, reject) => {
    const release = () => {
      stream?.getTracks().forEach((t) => t.stop());
      if (context.state !== 'closed') context.close();
      current = undefined;
    };
    const fail = (error) => { release(); unload(); reject(Object.assign(error, { transcript })); };

    current = {
      stop() {
        if (stopped) return;
        stopped = true;
        if (node) node.port.postMessage('flush');
        else if (ready) worker.postMessage({ type: 'stop' });
      },
    };

    const listen = async () => {
      if (!navigator.mediaDevices) throw new Error('microphone unavailable (the page needs https)');
      stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1 } });
      await context.audioWorklet.addModule('recorder.js');
      let source;
      try {
        source = context.createMediaStreamSource(stream);
      } catch {
        await context.close(); // Firefox: the context must run at the microphone's rate
        context = new AudioContext();
        await context.audioWorklet.addModule('recorder.js');
        source = context.createMediaStreamSource(stream);
      }
      worker.onmessage = ({ data }) => {
        if (data.type === 'error') return fail(new Error(data.message));
        if (data.type === 'ready') {
          ready = true;
          if (stopped) return worker.postMessage({ type: 'stop' });
          node = new AudioWorkletNode(context, 'recorder');
          node.port.onmessage = ({ data: samples }) => {
            if (!samples) return worker.postMessage({ type: 'stop' });
            let sum = 0;
            for (const x of samples) sum += x * x;
            onLevel(Math.min(1, Math.sqrt(sum / samples.length) * 8));
            worker.postMessage({ type: 'audio', samples }, [samples.buffer]);
          };
          source.connect(node).connect(context.destination);
          return onReady();
        }
        transcript = transcript.apply(data.json);
        onText(transcript);
        if (data.type === 'done') { release(); resolve(transcript); }
      };
      worker.onerror = (e) => fail(new Error(e.message || 'recognizer crashed'));
      worker.postMessage({ type: 'start', ...config });
    };
    listen().catch(fail);
  });
}
