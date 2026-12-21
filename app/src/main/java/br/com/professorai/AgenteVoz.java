package br.com.professorai;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Voz rápida do Professor AI (mesmo esquema do Blind AI): o microfone fica aberto e vai, por dentro do servidor ponte, para o
 * agente de voz da ElevenLabs; a voz do professor volta e toca aqui na hora, e falar por cima corta a fala. O conteúdo da aula
 * o agente pede ao motor do Professor AI e fala o resultado. Se o servidor ou a internet falharem, `caiu` avisa e a conversa
 * ao vivo termina (não há modo antigo de reserva).
 */
final class AgenteVoz {
    interface Ouvinte {
        void abriu();                         // microfone e voz prontos: pode falar
        void voce(String texto);              // o que o estudante disse (já transcrito)
        void professor(String texto);         // o que o professor está dizendo
        void ferramenta(String pedido);       // o professor foi buscar o conteúdo da aula
        void resposta(JSONObject respostaJson); // resposta completa do motor da aula (quadro, exercício, vídeo...)
        void interrompeu();                   // o estudante falou por cima
        void caiu(String motivo);             // parou
    }

    private static final int TAXA = 16000;
    private static final int PEDACO = 3200;   // 100 ms

    private final String servidor;
    private final Ouvinte ouvinte;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<byte[]> fila = new LinkedBlockingQueue<>(40);
    // O agente manda a fala bem mais rápido do que ela toca. Escrever no AudioTrack bloqueia, então quem escreve é uma thread só
    // dela: a thread de eventos nunca espera o som e o corte por interrupção vale na hora.
    private final LinkedBlockingQueue<byte[]> saida = new LinkedBlockingQueue<>();
    private final Object trava = new Object();
    private volatile boolean ativo;
    private volatile String id = "";
    private volatile int geracao;       // sobe a cada corte: pedaço pego antes do corte não toca depois dele
    private AudioRecord gravador;
    private AudioTrack toca;
    private final AudioManager som;
    private int modoAntes = AudioManager.MODE_NORMAL;
    private boolean rotaMexida;

    AgenteVoz(Context c, String servidor, Ouvinte o) {
        this.servidor = servidor;
        this.ouvinte = o;
        this.som = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
    }

    boolean ativo() { return ativo; }

    /** Modo de conversa (o cancelamento de eco funciona) mas com a voz no ALTO-FALANTE; com fone conectado, respeita e não mexe. */
    private void falarNoAltoFalante() {
        try {
            modoAntes = som.getMode();
            AudioDeviceInfo alto = null;
            boolean fone = false;
            for (AudioDeviceInfo d : som.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                switch (d.getType()) {
                    case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: alto = d; break;
                    case AudioDeviceInfo.TYPE_WIRED_HEADSET: case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                    case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                    case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLE_HEADSET: fone = true; break;
                    default:
                }
            }
            if (fone) return;
            som.setMode(AudioManager.MODE_IN_COMMUNICATION);
            if (android.os.Build.VERSION.SDK_INT >= 31 && alto != null) som.setCommunicationDevice(alto);
            else som.setSpeakerphoneOn(true);
            rotaMexida = true;
        } catch (RuntimeException ignored) { }
    }

    private void devolverRota() {
        if (!rotaMexida) return;
        rotaMexida = false;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31) som.clearCommunicationDevice(); else som.setSpeakerphoneOn(false);
            som.setMode(modoAntes);
        } catch (RuntimeException ignored) { }
    }

    /** Abre a conversa no servidor e liga microfone e alto-falante. `contexto` leva série, matéria, perfil do aluno etc. */
    void iniciar(JSONObject contexto) {
        if (ativo) return;
        ativo = true;
        new Thread(() -> {
            TutorClient.VoiceHttp r = TutorClient.voiceOpen(servidor, contexto);
            String novo = r.json == null ? "" : r.json.optString("id", "");
            if (!ativo) {
                if (!novo.isEmpty()) TutorClient.voiceClose(servidor, novo);
                return;
            }
            if (!r.ok || novo.isEmpty()) {
                cair(r.status == 503 ? "A voz rápida está sem a chave da ElevenLabs no servidor."
                    : r.status == 404 ? "O servidor está com uma versão antiga, sem a voz rápida."
                    : (r.error.isEmpty() ? "Não consegui abrir a voz rápida." : r.error));
                return;
            }
            id = novo;
            falarNoAltoFalante();
            if (!abrirSaida() || !abrirMicrofone()) { cair("Não consegui abrir o áudio do aparelho."); return; }
            new Thread(this::capturar, "voz-mic").start();
            new Thread(this::enviar, "voz-envio").start();
            new Thread(this::escutarEventos, "voz-eventos").start();
            new Thread(this::tocador, "voz-som").start();
            main.post(() -> { if (ativo) ouvinte.abriu(); });
        }, "voz-abrir").start();
    }

    /** Avisa o agente de que o assunto da aula mudou (sem reabrir a conversa). */
    void atualizarContexto(String texto) {
        final String atual = id;
        if (!ativo || atual.isEmpty() || texto == null || texto.isEmpty()) return;
        new Thread(() -> TutorClient.voiceContext(servidor, atual, texto), "voz-contexto").start();
    }

    void parar() {
        if (!ativo) return;
        ativo = false;
        AudioRecord g = gravador;
        gravador = null;
        if (g != null) { try { g.stop(); } catch (RuntimeException ignored) { } g.release(); }
        synchronized (trava) {
            if (toca != null) { try { toca.stop(); } catch (RuntimeException ignored) { } toca.release(); toca = null; }
        }
        fila.clear();
        saida.clear();
        devolverRota();
        final String antigo = id;
        id = "";
        if (!antigo.isEmpty()) new Thread(() -> TutorClient.voiceClose(servidor, antigo), "voz-fechar").start();
    }

    private void cair(String motivo) {
        if (!ativo) return;
        parar();
        main.post(() -> ouvinte.caiu(motivo));
    }

    private boolean abrirSaida() {
        try {
            int min = AudioTrack.getMinBufferSize(TAXA, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioTrack t = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                new AudioFormat.Builder().setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                Math.max(min, TAXA * 2), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
            t.play();
            synchronized (trava) { toca = t; }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean abrirMicrofone() {
        try {
            int min = AudioRecord.getMinBufferSize(TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord g = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, TAXA, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, Math.max(min, PEDACO * 8));
            if (g.getState() != AudioRecord.STATE_INITIALIZED) { g.release(); return false; }
            int sessao = g.getAudioSessionId();
            if (AcousticEchoCanceler.isAvailable()) { AcousticEchoCanceler e = AcousticEchoCanceler.create(sessao); if (e != null) e.setEnabled(true); }
            if (NoiseSuppressor.isAvailable()) { NoiseSuppressor n = NoiseSuppressor.create(sessao); if (n != null) n.setEnabled(true); }
            if (AutomaticGainControl.isAvailable()) { AutomaticGainControl c = AutomaticGainControl.create(sessao); if (c != null) c.setEnabled(true); }
            g.startRecording();
            gravador = g;
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void capturar() {
        byte[] buf = new byte[PEDACO];
        while (ativo) {
            AudioRecord g = gravador;
            if (g == null) return;
            int lidos = 0;
            while (lidos < PEDACO && ativo) {
                int n = g.read(buf, lidos, PEDACO - lidos);
                if (n <= 0) { cair("O microfone parou."); return; }
                lidos += n;
            }
            byte[] copia = buf.clone();
            if (!fila.offer(copia)) { fila.poll(); fila.offer(copia); }
        }
    }

    private void enviar() {
        int falhas = 0;
        while (ativo) {
            try {
                byte[] primeiro = fila.poll(500, TimeUnit.MILLISECONDS);
                if (primeiro == null) continue;
                ByteArrayOutputStream junto = new ByteArrayOutputStream();
                junto.write(primeiro);
                byte[] mais;
                while (junto.size() < PEDACO * 3 && (mais = fila.poll()) != null) junto.write(mais);
                int status = TutorClient.voiceSendAudio(servidor, id, junto.toByteArray());
                if (status >= 200 && status < 300) { falhas = 0; continue; }
                if (status == 404) { cair("O servidor perdeu a conversa por voz."); return; }
                if (++falhas >= 8) { cair("Perdi a conexão com o servidor."); return; }
            } catch (Exception e) {
                if (!ativo) return;
            }
        }
    }

    /** Chamada pela thread de eventos: só enfileira (nunca bloqueia). */
    private void tocar(byte[] pcm) { saida.offer(pcm); }

    private void tocador() {
        while (ativo) {
            try {
                byte[] pcm = saida.poll(300, TimeUnit.MILLISECONDS);
                if (pcm == null) continue;
                int g = geracao;
                AudioTrack t;
                synchronized (trava) { t = toca; }
                if (t == null) continue;
                int pos = 0;
                while (pos < pcm.length && ativo && g == geracao) {   // em fatias: um corte para a fala em até ~100 ms
                    int n = Math.min(PEDACO, pcm.length - pos);
                    int w = t.write(pcm, pos, n);
                    if (w <= 0) break;
                    pos += w;
                }
            } catch (InterruptedException e) {
                return;
            } catch (RuntimeException ignored) { }
        }
    }

    private void cortarFala() {
        geracao++;
        saida.clear();
        synchronized (trava) {
            if (toca != null) { try { toca.pause(); toca.flush(); toca.play(); } catch (RuntimeException ignored) { } }
        }
    }

    private void escutarEventos() {
        int ultimo = 0, falhas = 0;
        while (ativo) {
            TutorClient.VoiceHttp r = TutorClient.voiceEvents(servidor, id, ultimo);
            if (!ativo) return;
            if (!r.ok) {
                if (r.status == 404) { cair("O servidor perdeu a conversa por voz."); return; }
                if (++falhas >= 5) { cair("Perdi a conexão com o servidor."); return; }
                try { Thread.sleep(800); } catch (InterruptedException e) { return; }
                continue;
            }
            falhas = 0;
            JSONArray ev = r.json == null ? null : r.json.optJSONArray("eventos");
            if (ev == null) continue;
            for (int i = 0; i < ev.length(); i++) {
                JSONObject e = ev.optJSONObject(i);
                if (e == null) continue;
                ultimo = Math.max(ultimo, e.optInt("seq"));
                final String tipo = e.optString("tipo"), texto = e.optString("texto");
                if (tipo.equals("audio")) { tocar(Base64.decode(e.optString("audio"), Base64.DEFAULT)); continue; }
                if (tipo.equals("interrompeu")) cortarFala();
                if (tipo.equals("erro")) { cair("A voz rápida falhou. " + texto); return; }
                if (tipo.equals("fim")) { cair("A conversa por voz terminou."); return; }
                final JSONObject resposta = e.optJSONObject("resposta");
                main.post(() -> {
                    if (!ativo) return;
                    switch (tipo) {
                        case "voce": ouvinte.voce(texto); break;
                        case "professor": ouvinte.professor(texto); break;
                        case "ferramenta": ouvinte.ferramenta(texto); break;
                        case "resposta": if (resposta != null) ouvinte.resposta(resposta); break;
                        case "interrompeu": ouvinte.interrompeu(); break;
                        default:
                    }
                });
            }
        }
    }
}
