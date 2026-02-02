package casa.squid.jack.midi;

import javax.sound.midi.MidiDevice;

/**
 * MidiDevice.Info implementation for JACK MIDI devices.
 */
final class JackMidiDeviceInfo extends MidiDevice.Info {

    private final int index;
    private final boolean isInput;

    JackMidiDeviceInfo(String name, String clientName, String portName, 
                       int index, boolean isInput) {
        super(name,                           // name
              "JACK Audio Connection Kit",    // vendor
              "JACK MIDI " + (isInput ? "Input" : "Output") + " Port: " 
                  + clientName + ":" + portName,  // description
              "1.0");                         // version
        this.index = index;
        this.isInput = isInput;
    }

    int getIndex() {
        return index;
    }

    boolean isInput() {
        return isInput;
    }
}
