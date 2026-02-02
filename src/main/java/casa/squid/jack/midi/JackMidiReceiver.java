package casa.squid.jack.midi;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.Receiver;

/**
 * Receiver implementation for JACK MIDI output devices.
 * <p>
 * Receives MIDI messages from the application and queues them for
 * transmission via JACK.
 */
final class JackMidiReceiver implements Receiver {

    private final JackMidiOutDevice device;
    private volatile boolean closed;

    JackMidiReceiver(JackMidiOutDevice device) {
        this.device = device;
    }

    @Override
    public void send(MidiMessage message, long timeStamp) {
        if (closed) {
            throw new IllegalStateException("Receiver is closed");
        }
        device.queueMessage(message, timeStamp);
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            device.removeReceiver(this);
        }
    }
}
