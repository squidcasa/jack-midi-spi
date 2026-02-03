package casa.squid.jack.midi;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.spi.MidiDeviceProvider;

import org.jaudiolibs.jnajack.Jack;
import org.jaudiolibs.jnajack.JackClient;
import org.jaudiolibs.jnajack.JackException;
import org.jaudiolibs.jnajack.JackOptions;
import org.jaudiolibs.jnajack.JackPort;
import org.jaudiolibs.jnajack.JackPortFlags;
import org.jaudiolibs.jnajack.JackPortType;
import org.jaudiolibs.jnajack.JackStatus;

/**
 * SPI provider for JACK MIDI devices.
 * <p>
 * Creates JACK MIDI input and output ports that appear as javax.sound.midi devices.
 * <p>
 * System properties:
 * <ul>
 *   <li>{@code casa.squid.jack.midi.client.name} - JACK client name (default: "java-jack")</li>
 *   <li>{@code casa.squid.jack.midi.inputs} - Number of MIDI input ports (default: 1)</li>
 *   <li>{@code casa.squid.jack.midi.outputs} - Number of MIDI output ports (default: 1)</li>
 * </ul>
 */
public final class JackMidiDeviceProvider extends MidiDeviceProvider {

    public static final String PROP_CLIENT_NAME = "casa.squid.jack.midi.client.name";
    public static final String PROP_NUM_INPUTS = "casa.squid.jack.midi.inputs";
    public static final String PROP_NUM_OUTPUTS = "casa.squid.jack.midi.outputs";

    private static final String DEFAULT_CLIENT_NAME = "java-jack";
    private static final int DEFAULT_NUM_INPUTS = 1;
    private static final int DEFAULT_NUM_OUTPUTS = 1;

    // Static singleton state - shared across all provider instances
    private static final Object LOCK = new Object();
    private static volatile MidiDevice.Info[] deviceInfos;
    private static volatile JackMidiDevice[] devices;
    private static volatile JackClient jackClient;
    private static volatile boolean initialized;
    private static volatile Throwable initError;

    public JackMidiDeviceProvider() {
    }

    private static void initialize() {
        if (initialized) {
            return;
        }
        synchronized (LOCK) {
            if (initialized) {
                return;
            }
            initialized = true;

            try {
                String clientName = System.getProperty(PROP_CLIENT_NAME, DEFAULT_CLIENT_NAME);
                int numInputs = getIntProperty(PROP_NUM_INPUTS, DEFAULT_NUM_INPUTS);
                int numOutputs = getIntProperty(PROP_NUM_OUTPUTS, DEFAULT_NUM_OUTPUTS);

                Jack jack = Jack.getInstance();
                EnumSet<JackStatus> status = EnumSet.noneOf(JackStatus.class);
                jackClient = jack.openClient(clientName,
                                             EnumSet.of(JackOptions.JackNoStartServer), status);

                String actualClientName = jackClient.getName();

                List<MidiDevice.Info> infos = new ArrayList<>();
                List<JackMidiDevice> devs = new ArrayList<>();

                // Create input ports (JACK input = we receive MIDI = Transmitter)
                for (int i = 0; i < numInputs; i++) {
                    String portName = "in" + (i + 1);
                    JackPort port = jackClient.registerPort(portName,
                                                            JackPortType.MIDI, JackPortFlags.JackPortIsInput);

                    JackMidiInDevice device = new JackMidiInDevice(
                                                                   actualClientName, portName, port, i);
                    infos.add(device.getDeviceInfo());
                    devs.add(device);
                }

                // Create output ports (JACK output = we send MIDI = Receiver)
                for (int i = 0; i < numOutputs; i++) {
                    String portName = "out" + (i + 1);
                    JackPort port = jackClient.registerPort(portName,
                                                            JackPortType.MIDI, JackPortFlags.JackPortIsOutput);

                    JackMidiOutDevice device = new JackMidiOutDevice(
                                                                     actualClientName, portName, port, i);
                    infos.add(device.getDeviceInfo());
                    devs.add(device);
                }

                // Set up the process callback to handle all ports
                JackMidiDevice[] deviceArray = devs.toArray(new JackMidiDevice[0]);
                jackClient.setProcessCallback((client, nframes) -> {
                        for (JackMidiDevice dev : deviceArray) {
                            dev.process(nframes);
                        }
                        return true;
                    });

                jackClient.onShutdown(client -> {
                        for (JackMidiDevice dev : deviceArray) {
                            dev.jackShutdown();
                        }
                    });

                jackClient.activate();

                deviceInfos = infos.toArray(new MidiDevice.Info[0]);
                devices = deviceArray;

            } catch (JackException e) {
                initError = e;
                deviceInfos = new MidiDevice.Info[0];
                devices = new JackMidiDevice[0];
            }
        }
    }

    private static int getIntProperty(String name, int defaultValue) {
        String value = System.getProperty(name);
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                // Use default
            }
        }
        return defaultValue;
    }

    @Override
    public MidiDevice.Info[] getDeviceInfo() {
        initialize();
        MidiDevice.Info[] infos = deviceInfos;
        return infos != null ? infos.clone() : new MidiDevice.Info[0];
    }

    @Override
    public MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info, "info");
        initialize();

        MidiDevice.Info[] infos = deviceInfos;
        JackMidiDevice[] devs = devices;

        if (infos != null && devs != null) {
            for (int i = 0; i < infos.length; i++) {
                if (infos[i].equals(info)) {
                    return devs[i];
                }
            }
        }

        throw new IllegalArgumentException(
                                           String.format("MidiDevice %s not supported by this provider", info));
    }

    /**
     * Returns the initialization error, if any.
     * Useful for debugging when no devices appear.
     */
    public static Throwable getInitializationError() {
        initialize();
        return initError;
    }

    /**
     * Get the JACK client used by this provider.
     * May be null if initialization failed.
     */
    public static JackClient getJackClient() {
        initialize();
        return jackClient;
    }
}
