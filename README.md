# JACK MIDI SPI

A `javax.sound.midi` Service Provider Interface (SPI) implementation backed by JACK Audio Connection Kit.

This library provides JACK MIDI ports as standard Java MIDI devices, allowing any Java application using the `javax.sound.midi` API to send and receive MIDI through JACK. 

This also works with PipeWire, which is now the default sound server on most Linux desktop systems, since PipeWire is API/ABI compatible with Jack. This may require the use of `pw-jack` to make sure PipeWire can intercept the JACK API calls.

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

Once the JAR is on your classpath, JACK MIDI devices automatically appear in `MidiSystem.getMidiDeviceInfo()`. No code changes are required for existing applications. A single JACK client is created, named `java-jack`, with a configurable number of input/output ports (default = 1 each). So ports appear as `java-jack:in1`, `java-jack:out1`, etc.

Initially these ports will not be connected to anything. Use a JACK patch bay application such as qpwgraph, Helvum, Carla, Raysession, etc. to connect these ports to your devices or other applications, alternatively use JNAJack to connect ports programmatically.

Your MIDI devices will still show up `MidiSystem.getMidiDeviceInfo()`, there is unfortunately no way to disable the built-in SPI. However, avoid using these non-Jack Receiver/Transmitter devices. They use the ALSA RawMidi API under the hood, rather than the ALSA Sequencer API. This is a low level API which opens `/dev/snd/midi*` exclusively, blocking other applications (including Jack/PipeWire) from accessing the same device.

## Configuration

The following system properties can be used to configure the JACK client:

| Property                           | Default     | Description                 |
|------------------------------------|-------------|-----------------------------|
| `casa.squid.jack.midi.client.name` | `java-jack` | JACK client name            |
| `casa.squid.jack.midi.inputs`      | `1`         | Number of MIDI input ports  |
| `casa.squid.jack.midi.outputs`     | `1`         | Number of MIDI output ports |

Example:

```bash
java -Dcasa.squid.jack.midi.client.name=MyApp \
     -Dcasa.squid.jack.midi.inputs=2 \
     -Dcasa.squid.jack.midi.outputs=4 \
     -jar myapp.jar
```

This creates a JACK client named "MyApp" with 2 input ports and 4 output ports.

- **Input devices** (JACK input ports) receive MIDI from external sources and provide `Transmitter` instances
- **Output devices** (JACK output ports) send MIDI to external destinations and provide `Receiver` instances

## License

Copyright &copy; 2026 Arne Brasseur

Licensed under the terms of the LGPL 3.0, see LICENSE.

## Dependencies

- [JNAJack](https://github.com/jaudiolibs/jnajack) - Java bindings for JACK
- [JNA](https://github.com/java-native-access/jna) - Java Native Access (transitive)
