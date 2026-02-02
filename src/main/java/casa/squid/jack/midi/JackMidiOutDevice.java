package casa.squid.jack.midi;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Transmitter;

import org.jaudiolibs.jnajack.JackException;
import org.jaudiolibs.jnajack.JackMidi;
import org.jaudiolibs.jnajack.JackPort;

/**
 * JACK MIDI output device (sends MIDI to JACK, provides Receivers).
 * <p>
 * A JACK output port sends MIDI data to external destinations connected to it.
 * This device provides Receivers that queue MIDI messages to be sent during
 * the next JACK process cycle.
 */
final class JackMidiOutDevice extends JackMidiDevice {

    private final List<JackMidiReceiver> receivers = new CopyOnWriteArrayList<>();
    
    // Ring buffer for thread-safe message passing from Receiver to process callback
    // Using a simple array-based queue with volatile indices
    private static final int QUEUE_SIZE = 1024;
    private final QueuedMessage[] messageQueue = new QueuedMessage[QUEUE_SIZE];
    private volatile int writeIndex = 0;
    private volatile int readIndex = 0;
    
    // Pre-allocated ByteBuffer for realtime-safe writing
    private final ByteBuffer writeBuffer = ByteBuffer.allocateDirect(256);

    JackMidiOutDevice(String clientName, String portName, JackPort port, int index) {
        super(clientName, portName, port, index, false);
        // Pre-allocate queue entries
        for (int i = 0; i < QUEUE_SIZE; i++) {
            messageQueue[i] = new QueuedMessage();
        }
    }

    @Override
    public int getMaxReceivers() {
        return -1; // Unlimited receivers
    }

    @Override
    public int getMaxTransmitters() {
        return 0; // Output device - no transmitters
    }

    @Override
    public Receiver getReceiver() throws MidiUnavailableException {
        if (!isOpen()) {
            open();
        }
        JackMidiReceiver receiver = new JackMidiReceiver(this);
        receivers.add(receiver);
        return receiver;
    }

    @Override
    public List<Receiver> getReceivers() {
        return Collections.unmodifiableList(new ArrayList<>(receivers));
    }

    @Override
    public Transmitter getTransmitter() throws MidiUnavailableException {
        throw new MidiUnavailableException("MIDI OUT device has no transmitters");
    }

    @Override
    public List<Transmitter> getTransmitters() {
        return Collections.emptyList();
    }

    @Override
    protected void doClose() {
        for (JackMidiReceiver r : receivers) {
            r.close();
        }
        receivers.clear();
    }

    void removeReceiver(JackMidiReceiver receiver) {
        receivers.remove(receiver);
    }

    /**
     * Queue a MIDI message to be sent in the next process cycle.
     * Called from Receiver.send() - may be called from any thread.
     */
    void queueMessage(MidiMessage message, long timestamp) {
        int nextWrite = (writeIndex + 1) % QUEUE_SIZE;
        if (nextWrite == readIndex) {
            // Queue full - drop message
            return;
        }
        
        QueuedMessage qm = messageQueue[writeIndex];
        byte[] data = message.getMessage();
        qm.set(data, data.length, timestamp);
        writeIndex = nextWrite;
    }

    @Override
    void process(int nframes) {
        try {
            // Clear the output buffer at the start of each cycle
            JackMidi.clearBuffer(port);

            if (!open) {
                return;
            }

            // Write all queued messages with time=0 (start of buffer)
            // A more sophisticated implementation could use timestamps to
            // spread events across the buffer
            while (readIndex != writeIndex) {
                QueuedMessage qm = messageQueue[readIndex];
                
                if (qm.length > 0 && qm.length <= writeBuffer.capacity()) {
                    writeBuffer.clear();
                    writeBuffer.put(qm.data, 0, qm.length);
                    writeBuffer.flip();
                    JackMidi.eventWrite(port, 0, writeBuffer, qm.length);
                }
                
                readIndex = (readIndex + 1) % QUEUE_SIZE;
            }
        } catch (JackException e) {
            // Silently ignore - we're in the realtime callback
            // and can't do much about it
        }
    }

    /**
     * Simple container for queued MIDI messages.
     */
    private static final class QueuedMessage {
        final byte[] data = new byte[256];
        int length;
        long timestamp;

        void set(byte[] src, int len, long ts) {
            this.length = Math.min(len, data.length);
            System.arraycopy(src, 0, data, 0, this.length);
            this.timestamp = ts;
        }
    }
}
