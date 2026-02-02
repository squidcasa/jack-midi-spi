package casa.squid.jack.midi;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.SysexMessage;
import javax.sound.midi.Transmitter;

import org.jaudiolibs.jnajack.JackException;
import org.jaudiolibs.jnajack.JackMidi;
import org.jaudiolibs.jnajack.JackPort;

/**
 * JACK MIDI input device (receives MIDI from JACK, provides Transmitters).
 * <p>
 * A JACK input port receives MIDI data from external sources connected to it.
 * This device provides Transmitters that forward the received MIDI messages
 * to connected Receivers.
 */
final class JackMidiInDevice extends JackMidiDevice {

    private final List<JackMidiTransmitter> transmitters = new CopyOnWriteArrayList<>();
    
    // Reusable event object for realtime-safe reading
    private final JackMidi.Event event = new JackMidi.Event();

    JackMidiInDevice(String clientName, String portName, JackPort port, int index) {
        super(clientName, portName, port, index, true);
    }

    @Override
    public int getMaxReceivers() {
        return 0; // Input device - no receivers
    }

    @Override
    public int getMaxTransmitters() {
        return -1; // Unlimited transmitters
    }

    @Override
    public Receiver getReceiver() throws MidiUnavailableException {
        throw new MidiUnavailableException("MIDI IN device has no receivers");
    }

    @Override
    public List<Receiver> getReceivers() {
        return Collections.emptyList();
    }

    @Override
    public Transmitter getTransmitter() throws MidiUnavailableException {
        if (!isOpen()) {
            open();
        }
        JackMidiTransmitter transmitter = new JackMidiTransmitter(this);
        transmitters.add(transmitter);
        return transmitter;
    }

    @Override
    public List<Transmitter> getTransmitters() {
        return Collections.unmodifiableList(new ArrayList<>(transmitters));
    }

    @Override
    protected void doClose() {
        for (JackMidiTransmitter t : transmitters) {
            t.close();
        }
        transmitters.clear();
    }

    void removeTransmitter(JackMidiTransmitter transmitter) {
        transmitters.remove(transmitter);
    }

    @Override
    void process(int nframes) {
        if (!open || transmitters.isEmpty()) {
            return;
        }

        try {
            int eventCount = JackMidi.getEventCount(port);
            for (int i = 0; i < eventCount; i++) {
                JackMidi.eventGet(event, port, i);
                
                int time = event.time();
                int size = event.size();
                
                if (size > 0) {
                    // Read MIDI data - using allocation (we're dispatching to Java code anyway)
                    byte[] data = new byte[size];
                    event.read(data);
                    
                    MidiMessage message = createMidiMessage(data);
                    if (message != null) {
                        // Convert frame time to microseconds
                        // For simplicity, we use -1 (immediate) since precise timing
                        // would require access to JACK's frame time conversion
                        long timestamp = -1;
                        
                        // Dispatch to all transmitters
                        for (JackMidiTransmitter t : transmitters) {
                            t.dispatch(message, timestamp);
                        }
                    }
                }
            }
        } catch (JackException e) {
            // Silently ignore - we're in the realtime callback
            // and can't do much about it
        }
    }

    /**
     * Create an appropriate MidiMessage from raw MIDI bytes.
     */
    private static MidiMessage createMidiMessage(byte[] data) {
        if (data.length == 0) {
            return null;
        }

        int status = data[0] & 0xFF;
        
        try {
            if (status == 0xF0 || status == 0xF7) {
                // SysEx message
                SysexMessage msg = new SysexMessage();
                msg.setMessage(data, data.length);
                return msg;
            } else if (status >= 0x80) {
                // Channel or system message
                ShortMessage msg = new ShortMessage();
                switch (data.length) {
                    case 1:
                        msg.setMessage(status);
                        break;
                    case 2:
                        msg.setMessage(status, data[1] & 0xFF, 0);
                        break;
                    case 3:
                    default:
                        msg.setMessage(status, data[1] & 0xFF, data[2] & 0xFF);
                        break;
                }
                return msg;
            }
        } catch (Exception e) {
            // Invalid MIDI data - ignore
        }
        
        return null;
    }
}
