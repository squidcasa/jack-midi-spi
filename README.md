# JACK MIDI SPI

A javax.sound.midi Service Provider Interface (SPI) implementation backed by JACK Audio Connection Kit.

This library provides JACK MIDI ports as standard Java MIDI devices, allowing any Java application using the javax.sound.midi API to send and receive MIDI through JACK.

## Requirements

- Java 11+
- JACK Audio Connection Kit (jackd/jackd2) installed and running
- [JNAJack](https://github.com/jaudiolibs/jnajack) 1.5.1+

## Installation

### Maven

```xml
<dependency>
    <groupId>casa.squid</groupId>
    <artifactId>jack-midi-spi</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

### Building from Source

```bash
mvn install
```

## Usage

Once the JAR is on your classpath, JACK MIDI devices automatically appear in `MidiSystem.getMidiDeviceInfo()`. No code changes are required for existing applications.

### Listing Available Devices

```java
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiDevice;

for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
    System.out.println(info.getName() + " - " + info.getDescription());
}
```

### Sending MIDI Output

```java
import javax.sound.midi.*;

// Find JACK output device
for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
    if (info.getVendor().contains("JACK") && info.getName().contains("out")) {
        MidiDevice device = MidiSystem.getMidiDevice(info);
        device.open();
        
        Receiver receiver = device.getReceiver();
        
        // Send a Note On message
        ShortMessage noteOn = new ShortMessage();
        noteOn.setMessage(ShortMessage.NOTE_ON, 0, 60, 100);
        receiver.send(noteOn, -1);
        
        // ... later
        receiver.close();
        device.close();
        break;
    }
}
```

### Receiving MIDI Input

```java
import javax.sound.midi.*;

// Find JACK input device
for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
    if (info.getVendor().contains("JACK") && info.getName().contains("in")) {
        MidiDevice device = MidiSystem.getMidiDevice(info);
        device.open();
        
        Transmitter transmitter = device.getTransmitter();
        transmitter.setReceiver(new Receiver() {
            @Override
            public void send(MidiMessage message, long timeStamp) {
                System.out.println("Received: " + message);
            }
            
            @Override
            public void close() {}
        });
        
        // Keep running to receive messages...
        break;
    }
}
```

## Configuration

The following system properties can be used to configure the JACK client:

| Property | Default | Description |
|----------|---------|-------------|
| `casa.squid.jack.midi.client.name` | `Java` | JACK client name |
| `casa.squid.jack.midi.inputs` | `1` | Number of MIDI input ports |
| `casa.squid.jack.midi.outputs` | `1` | Number of MIDI output ports |

Example:

```bash
java -Dcasa.squid.jack.midi.client.name=MyApp \
     -Dcasa.squid.jack.midi.inputs=2 \
     -Dcasa.squid.jack.midi.outputs=4 \
     -jar myapp.jar
```

This creates a JACK client named "MyApp" with 2 input ports and 4 output ports.

## Port Naming

Ports are named following the pattern:
- Input ports: `in 1`, `in 2`, `in 3`, ...
- Output ports: `out 1`, `out 2`, `out 3`, ...

The full JACK port name includes the client name, e.g., `Java:in 1` or `MyApp:out 2`.

## Architecture

```
+-------------------+     +------------------+     +------------------+
| Java Application  |     | JACK MIDI SPI    |     | JACK Server      |
|                   |     |                  |     |                  |
| MidiSystem.       | --> | JackMidiDevice   | --> | JACK MIDI Ports  |
| getMidiDevice()   |     | Provider         |     |                  |
|                   |     |                  |     |                  |
| Receiver.send()   | --> | JackMidiOut      | --> | out 1, out 2...  |
|                   |     | Device           |     |                  |
|                   |     |                  |     |                  |
| Transmitter.      | <-- | JackMidiIn       | <-- | in 1, in 2...    |
| setReceiver()     |     | Device           |     |                  |
+-------------------+     +------------------+     +------------------+
```

- **Input devices** (JACK input ports) receive MIDI from external sources and provide `Transmitter` instances
- **Output devices** (JACK output ports) send MIDI to external destinations and provide `Receiver` instances

## Thread Safety

- Output messages are queued in a lock-free ring buffer and sent during the JACK process callback
- Input messages are dispatched directly from the JACK process callback to registered receivers
- The process callback is realtime-safe (no allocations, no blocking)

## Troubleshooting

### No devices appear

1. Ensure JACK server is running (`jackd` or via QjackCtl)
2. Check that JNAJack can find the JACK library:
   ```java
   try {
       Jack.getInstance();
   } catch (JackException e) {
       System.err.println("JACK not available: " + e.getMessage());
   }
   ```

### Devices appear but won't open

The JACK server may have shut down or the client was disconnected. Create a new provider instance or restart the application.

### Messages are dropped

The output queue has a fixed size (1024 messages). If you're sending messages faster than JACK can process them, consider:
- Reducing the message rate
- Increasing the JACK buffer size

## License

LGPL (same as JNAJack)

## Dependencies

- [JNAJack](https://github.com/jaudiolibs/jnajack) - Java bindings for JACK
- [JNA](https://github.com/java-native-access/jna) - Java Native Access (transitive)
