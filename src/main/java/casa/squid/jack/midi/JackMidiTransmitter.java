package casa.squid.jack.midi;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.Receiver;
import javax.sound.midi.Transmitter;

/**
 * Transmitter implementation for JACK MIDI input devices.
 * <p>
 * Receives MIDI data from JACK and forwards it to the connected Receiver.
 */
final class JackMidiTransmitter implements Transmitter {

    private final JackMidiInDevice device;
    private volatile Receiver receiver;
    private volatile boolean closed;

    JackMidiTransmitter(JackMidiInDevice device) {
        this.device = device;
    }

    @Override
    public void setReceiver(Receiver receiver) {
        this.receiver = receiver;
    }

    @Override
    public Receiver getReceiver() {
        return receiver;
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            device.removeTransmitter(this);
        }
    }

    /**
     * Dispatch a MIDI message to the connected receiver.
     * Called from the JACK process callback thread.
     */
    void dispatch(MidiMessage message, long timestamp) {
        if (!closed) {
            Receiver r = receiver;
            if (r != null) {
                try {
                    r.send(message, timestamp);
                } catch (Exception e) {
                    // Receiver threw - ignore to keep processing
                }
            }
        }
    }
}
