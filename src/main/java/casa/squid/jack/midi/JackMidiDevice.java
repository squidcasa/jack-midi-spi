package casa.squid.jack.midi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Transmitter;

import org.jaudiolibs.jnajack.JackPort;

/**
 * Base class for JACK MIDI devices.
 */
abstract class JackMidiDevice implements MidiDevice {

    protected final JackMidiDeviceInfo info;
    protected final JackPort port;
    protected final String clientName;
    protected final String portName;

    protected volatile boolean open;
    protected volatile boolean jackShutdown;

    JackMidiDevice(String clientName, String portName, JackPort port, 
                   int index, boolean isInput) {
        this.clientName = clientName;
        this.portName = portName;
        this.port = port;
        this.info = new JackMidiDeviceInfo(
            clientName + ":" + portName,
            clientName, 
            portName, 
            index, 
            isInput);
    }

    @Override
    public Info getDeviceInfo() {
        return info;
    }

    @Override
    public void open() throws MidiUnavailableException {
        if (jackShutdown) {
            throw new MidiUnavailableException("JACK server has shut down");
        }
        open = true;
    }

    @Override
    public void close() {
        open = false;
        doClose();
    }

    protected abstract void doClose();

    @Override
    public boolean isOpen() {
        return open && !jackShutdown;
    }

    @Override
    public long getMicrosecondPosition() {
        return -1; // Not supported
    }

    /**
     * Called from the JACK process callback.
     * Implementations must be realtime-safe.
     */
    abstract void process(int nframes);

    /**
     * Called when the JACK server shuts down.
     */
    void jackShutdown() {
        jackShutdown = true;
        close();
    }
}
