# JNAJack API Documentation

A Java wrapper library for the [JACK Audio Connection Kit](http://jackaudio.org/) using JNA (Java Native Access).

## Overview

JNAJack provides Java bindings for JACK, enabling professional audio applications to be built in Java with low-latency audio I/O, MIDI support, and transport synchronization.

**Maven Coordinates:**
```xml
<groupId>casa.squid</groupId>
<artifactId>jnajack</artifactId>
<version>1.5.1</version>
```

**License:** GNU Lesser General Public License (LGPL)

**Dependencies:** JNA 5.0.0+

---

## Table of Contents

- [Package Structure](#package-structure)
- [Core Classes](#core-classes)
  - [Jack](#jack)
  - [JackClient](#jackclient)
  - [JackPort](#jackport)
  - [JackPosition](#jackposition)
  - [JackMidi](#jackmidi)
  - [JackRingbuffer](#jackringbuffer)
  - [JackException](#jackexception)
- [Enums](#enums)
- [Callback Interfaces](#callback-interfaces)
- [Usage Examples](#usage-examples)
- [Realtime Considerations](#realtime-considerations)
- [Platform Notes](#platform-notes)

---

## Package Structure

```
org.jaudiolibs.jnajack
├── Jack.java                           # Main singleton entry point
├── JackClient.java                     # JACK client wrapper
├── JackPort.java                       # JACK port wrapper
├── JackPosition.java                   # Transport position information
├── JackMidi.java                       # MIDI utility functions
├── JackRingbuffer.java                 # Lock-free ringbuffer
├── JackException.java                  # Exception class
│
├── # Enums
├── JackOptions.java                    # Client open options
├── JackStatus.java                     # Client status flags
├── JackPortType.java                   # Port type definitions (AUDIO, MIDI)
├── JackPortFlags.java                  # Port capability flags
├── JackTransportState.java             # Transport state values
├── JackPositionBits.java               # Position validity flags
├── JackLatencyCallbackMode.java        # Latency callback modes
│
├── # Callback Interfaces
├── JackProcessCallback.java            # Audio processing callback
├── JackShutdownCallback.java           # Server shutdown notification
├── JackXrunCallback.java               # Xrun notification
├── JackBufferSizeCallback.java         # Buffer size change notification
├── JackSampleRateCallback.java         # Sample rate change notification
├── JackGraphOrderCallback.java         # Processing graph reorder notification
├── JackClientRegistrationCallback.java # Client registration notification
├── JackPortRegistrationCallback.java   # Port registration notification
├── JackPortConnectCallback.java        # Port connection notification
├── JackTimebaseCallback.java           # Timebase master callback
└── JackSyncCallback.java               # Slow-sync client callback
```

---

## Core Classes

### Jack

The main singleton entry point for the library. Loads the native JACK library and provides methods for creating clients and querying the server.

#### Getting the Instance

```java
Jack jack = Jack.getInstance();
```

Throws `JackException` if the native library cannot be loaded.

#### Methods

| Method | Returns | Description |
|--------|---------|-------------|
| `getInstance()` | `Jack` | Get the singleton instance |
| `openClient(String name, EnumSet<JackOptions> options, EnumSet<JackStatus> status)` | `JackClient` | Open a JACK client session |
| `getPorts(JackClient client, String regex, JackPortType type, EnumSet<JackPortFlags> flags)` | `String[]` | Get port names matching criteria |
| `connect(JackClient client, String source, String destination)` | `void` | Connect two ports |
| `disconnect(JackClient client, String source, String destination)` | `void` | Disconnect two ports |
| `getAllConnections(JackClient client, String fullPortName)` | `String[]` | Get all connections to a port |
| `getMaximumClientNameSize()` | `int` | Maximum allowed client name length |
| `getMaximumPortNameSize()` | `int` | Maximum port name length (including client prefix) |
| `getTime()` | `long` | Current JACK system time in microseconds |
| `createRingbuffer(long size)` | `JackRingbuffer` | Create a lock-free ringbuffer |

#### Parameters for `openClient`

- `name`: Client name (max `getMaximumClientNameSize()` characters)
- `options`: Set of `JackOptions` flags
- `status`: Empty set that will be filled with status flags on return

#### Parameters for `getPorts`

- `client`: The JACK client
- `regex`: Regular expression to match port names (null for all)
- `type`: Port type filter (null for all)
- `flags`: Port flags filter (null or empty for all)

---

### JackClient

Wraps a native JACK client. Created via `Jack.getInstance().openClient(...)`.

#### Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `getName()` | - | `String` | Get the client name |
| `registerPort(...)` | name, type, flags | `JackPort` | Create a new port |
| `unregisterPort(JackPort port)` | port | `int` | Remove a port |
| `activate()` | - | `void` | Start processing audio |
| `deactivate()` | - | `void` | Stop processing and disconnect all ports |
| `close()` | - | `void` | Disconnect from JACK server |
| `getSampleRate()` | - | `int` | Get system sample rate |
| `getBufferSize()` | - | `int` | Get maximum buffer size |
| `isRealtime()` | - | `boolean` | Check if running in realtime mode |

#### Callback Registration Methods

| Method | Callback Type | Notes |
|--------|---------------|-------|
| `setProcessCallback(callback)` | `JackProcessCallback` | Pass `null` to clear |
| `setXrunCallback(callback)` | `JackXrunCallback` | - |
| `setBuffersizeCallback(callback)` | `JackBufferSizeCallback` | - |
| `setSampleRateCallback(callback)` | `JackSampleRateCallback` | - |
| `setGraphOrderCallback(callback)` | `JackGraphOrderCallback` | Cannot call while activated |
| `setClientRegistrationCallback(callback)` | `JackClientRegistrationCallback` | Cannot call while activated |
| `setPortRegistrationCallback(callback)` | `JackPortRegistrationCallback` | Cannot call while activated |
| `setPortConnectCallback(callback)` | `JackPortConnectCallback` | Cannot call while activated |
| `setTimebaseCallback(callback, conditional)` | `JackTimebaseCallback` | Register as timebase master |
| `setSyncCallback(callback)` | `JackSyncCallback` | Register as slow-sync client |
| `onShutdown(callback)` | `JackShutdownCallback` | Call before `activate()` |

#### Timing Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `getLastFrameTime()` | - | `long` | Frame time at start of current process cycle (process callback only) |
| `getFrameTime()` | - | `long` | Estimated current time in frames |
| `framesToTime(long frames)` | frames | `long` | Convert frame count to microseconds |
| `timeToFrames(long time)` | time | `long` | Convert microseconds to frame count |

#### Transport Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `transportQuery(JackPosition position)` | position | `JackTransportState` | Query transport state and position |
| `transportLocate(int frame)` | frame | `boolean` | Reposition transport |
| `transportReposition(JackPosition position)` | position | `boolean` | Request new transport position |
| `getCurrentTransportFrame()` | - | `long` | Get estimated current transport frame |
| `transportStart()` | - | `void` | Start transport rolling |
| `transportStop()` | - | `void` | Stop transport |
| `setSyncTimeout(long timeout)` | timeout (microseconds) | `boolean` | Set timeout for slow-sync clients |
| `releaseTimebase()` | - | `void` | Release timebase master role |

---

### JackPort

Wraps a native JACK port for moving audio or MIDI data.

#### Fields

| Field | Type | Description |
|-------|------|-------------|
| `client` | `JackClient` | The client that owns this port (public final) |

#### Methods

| Method | Returns | Description |
|--------|---------|-------------|
| `getName()` | `String` | Full port name including "client_name:" prefix |
| `getShortName()` | `String` | Short port name without prefix |
| `getType()` | `JackPortType` | Get the port type |
| `getBuffer()` | `ByteBuffer` | Get direct ByteBuffer (valid inside process callback only) |
| `getFloatBuffer()` | `FloatBuffer` | Get direct FloatBuffer for audio (valid inside process callback only) |
| `getConnections()` | `String[]` | Get full names of connected ports |
| `getLatencyRange(JackLatencyRange range, JackLatencyCallbackMode mode)` | `void` | Fill latency range structure |

#### Nested Class: JackLatencyRange

```java
JackPort.JackLatencyRange range = new JackPort.JackLatencyRange();
port.getLatencyRange(range, JackLatencyCallbackMode.JackPlaybackLatency);
int minLatency = range.getMin();
int maxLatency = range.getMax();
```

---

### JackPosition

Wrapper for transport position information (bar, beat, tick, tempo, etc.).

#### Basic Methods

| Method | Returns | Description |
|--------|---------|-------------|
| `getUsecs()` | `long` | Monotonic time in microseconds |
| `getFrameRate()` | `int` | Current frame rate (per second) |
| `getFrame()` | `int` | Current frame number |
| `getValid()` | `EnumSet<JackPositionBits>` | Which fields contain valid data |
| `getValidBits()` | `int` | Raw valid bits (allocation-free) |
| `isValid(JackPositionBits bit)` | `boolean` | Check if a bit is set (allocation-free) |

#### BBT (Bar/Beat/Tick) Methods

| Getter | Setter | Type | Description |
|--------|--------|------|-------------|
| `getBar()` | `setBar(int)` | `int` | Current bar |
| `getBeat()` | `setBeat(int)` | `int` | Beat within bar |
| `getTick()` | `setTick(int)` | `int` | Tick within beat |
| `getBarStartTick()` | `setBarStartTick(double)` | `double` | Tick at bar start |
| `getBeatsPerBar()` | `setBeatsPerBar(float)` | `float` | Time signature numerator |
| `getBeatType()` | `setBeatType(float)` | `float` | Time signature denominator |
| `getTicksPerBeat()` | `setTicksPerBeat(double)` | `double` | Ticks per beat |
| `getBeatsPerMinute()` | `setBeatsPerMinute(double)` | `double` | Tempo in BPM |

#### Timecode Methods

| Method | Returns | Description |
|--------|---------|-------------|
| `getFrameTime()` | `double` | Current time in seconds |
| `getNextTime()` | `double` | Next sequential frame_time |
| `getBbtOffset()` | `int` | BBT frame offset |
| `getAudioFramesPerVideoFrame()` | `float` | Audio/video ratio |
| `getVideoOffset()` | `int` | Video frame offset |

#### Convenience Methods

```java
position.incrementBar();
position.incrementBeat();
position.incrementTick();
position.addToBar(int n);
position.addToBeat(int n);
position.addToTick(int n);
position.subtractFromBar(int n);
position.subtractFromBeat(int n);
position.subtractFromTick(int n);
position.addToBarStartTick(double d);
```

---

### JackMidi

Static utility functions for working with MIDI data in JACK port buffers.

#### Static Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `getEventCount(port)` | `JackPort` | `int` | Number of MIDI events in buffer |
| `eventGet(event, port, index)` | `Event`, `JackPort`, `int` | `void` | Get a MIDI event |
| `clearBuffer(port)` | `JackPort` | `void` | Clear MIDI buffer (call at start of each cycle for outputs) |
| `maxEventSize(port)` | `JackPort` | `int` | Size of largest event that can be stored |
| `eventWrite(port, time, data, data_size)` | `JackPort`, `int`, `byte[]`, `int` | `void` | Write a MIDI event |
| `eventWrite(port, time, src, count)` | `JackPort`, `int`, `ByteBuffer`, `int` | `void` | Write MIDI from ByteBuffer (allocation-free) |
| `getLostEventCount(port)` | `JackPort` | `int` | Events that could not be written |

#### Nested Class: JackMidi.Event

```java
JackMidi.Event event = new JackMidi.Event();  // Reuse this object
JackMidi.eventGet(event, midiPort, 0);

int time = event.time();       // Sample time from frame start
int size = event.size();       // Size of MIDI data in bytes

// Reading event data
byte[] data = new byte[size];
event.read(data);

// Or zero-copy access (allocation-free)
ByteBuffer buffer = event.asByteBuffer();

// Or copy to existing buffer
ByteBuffer dest = ByteBuffer.allocateDirect(size);
event.copyTo(dest);
```

---

### JackRingbuffer

Lock-free ringbuffer for thread-safe communication between a single reader and writer thread.

#### Creation and Cleanup

```java
JackRingbuffer ringbuffer = Jack.getInstance().createRingbuffer(65536);
// ... use ringbuffer ...
ringbuffer.free();  // Must call when done
```

#### Read/Write Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `read(dest, offset, count)` | `byte[]`, `int`, `long` | `long` | Read into byte array |
| `read(dest, count)` | `ByteBuffer`, `long` | `long` | Read into ByteBuffer (allocation-free) |
| `peek(dest, offset, count)` | `byte[]`, `int`, `long` | `long` | Read without moving pointer |
| `peek(dest, count)` | `ByteBuffer`, `long` | `long` | Peek into ByteBuffer (allocation-free) |
| `write(src, offset, count)` | `byte[]`, `int`, `long` | `long` | Write from byte array |
| `write(src, count)` | `ByteBuffer`, `long` | `long` | Write from ByteBuffer (allocation-free) |

#### Query Methods

| Method | Returns | Description |
|--------|---------|-------------|
| `getReadSpace()` | `long` | Bytes available for reading |
| `getWriteSpace()` | `long` | Bytes available for writing |

#### Advanced Methods

| Method | Parameters | Returns | Description |
|--------|------------|---------|-------------|
| `advanceReadPointer(count)` | `long` | `void` | Advance read pointer after getReadVector() |
| `advanceWritePointer(count)` | `long` | `void` | Advance write pointer after getWriteVector() |
| `reset()` | - | `void` | Reset to empty (NOT thread safe) |
| `mlock()` | - | `int` | Lock into memory (not realtime safe) |
| `getReadVector()` | - | `ReadWriteVector[]` | Get readable regions |
| `getReadVectorRT()` | - | `ReadWriteVector[]` | Get readable regions (allocation-free) |
| `getWriteVector()` | - | `ReadWriteVector[]` | Get writable regions |
| `getWriteVectorRT()` | - | `ReadWriteVector[]` | Get writable regions (allocation-free) |

#### Nested Class: ReadWriteVector

```java
ReadWriteVector[] vectors = ringbuffer.getReadVectorRT();
for (ReadWriteVector vec : vectors) {
    Pointer ptr = vec.getBuffer();
    long len = vec.getLength();
    ByteBuffer buf = vec.asByteBuffer();
    
    // Copy methods
    byte[] dest = new byte[(int)len];
    vec.read(dest, 0, (int)len);
}
```

---

### JackException

Exception thrown when JACK operations fail.

```java
try {
    Jack jack = Jack.getInstance();
} catch (JackException e) {
    System.err.println("Failed to initialize JACK: " + e.getMessage());
}
```

#### Constructors

- `JackException()`
- `JackException(String msg)`
- `JackException(Throwable e)`
- `JackException(String msg, Throwable e)`

---

## Enums

### JackOptions

Client open options.

| Value | Description |
|-------|-------------|
| `JackNullOption` | Null value (no options needed) |
| `JackNoStartServer` | Do not auto-start JACK server if not running |
| `JackUseExactName` | Use exact client name (fail if not unique) |
| `JackLoadName` | Load internal client from optional load_name (not supported) |
| `JackLoadInit` | Pass load_init string to internal client (not supported) |

### JackStatus

Status flags returned from client operations.

| Value | Description |
|-------|-------------|
| `JackFailure` | Overall operation failed |
| `JackInvalidOption` | Invalid or unsupported option |
| `JackNameNotUnique` | Client name was modified to be unique |
| `JackServerStarted` | JACK server was started by this operation |
| `JackServerFailed` | Unable to connect to JACK server |
| `JackServerError` | Communication error with server |
| `JackNoSuchClient` | Requested client does not exist |
| `JackLoadFailure` | Unable to load internal client |
| `JackInitFailure` | Unable to initialize client |
| `JackShmFailure` | Unable to access shared memory |
| `JackVersionError` | Protocol version mismatch |

### JackPortFlags

Port capability flags.

| Value | Description |
|-------|-------------|
| `JackPortIsInput` | Port can receive data |
| `JackPortIsOutput` | Data can be read from port |
| `JackPortIsPhysical` | Port corresponds to physical I/O |
| `JackPortCanMonitor` | Port supports monitoring |
| `JackPortIsTerminal` | Data is not passed to/from other ports |

**Note:** `JackPortIsInput` and `JackPortIsOutput` are mutually exclusive.

### JackPortType

Port type definitions.

| Constant | Type String | Description |
|----------|-------------|-------------|
| `AUDIO` | "32 bit float mono audio" | Audio port |
| `MIDI` | "8 bit raw midi" | MIDI port |

Custom port types can be created:
```java
JackPortType custom = new JackPortType("custom type string", bufferSize);
```

### JackTransportState

Transport state values.

| Value | Description |
|-------|-------------|
| `JackTransportStopped` | Transport halted |
| `JackTransportRolling` | Transport playing |
| `JackTransportLooping` | For OLD_TRANSPORT, now ignored |
| `JackTransportStarting` | Waiting for sync ready |
| `JackTransportNetStarting` | Waiting for network sync |

### JackPositionBits

Position validity flags.

| Value | Description |
|-------|-------------|
| `JackPositionBBT` | Bar, Beat, Tick valid |
| `JackPositionTimecode` | External timecode valid |
| `JackBBTFrameOffset` | BBT frame offset valid |
| `JackAudioVideoRatio` | Audio/video ratio valid |
| `JackVideoFrameOffset` | Video frame offset valid |

### JackLatencyCallbackMode

Latency callback modes.

| Value | Description |
|-------|-------------|
| `JackCaptureLatency` | Capture latency mode |
| `JackPlaybackLatency` | Playback latency mode |

---

## Callback Interfaces

### JackProcessCallback

Called on every process cycle in the realtime audio thread.

```java
public interface JackProcessCallback {
    boolean process(JackClient client, int nframes);
}
```

- **Returns:** `true` if OK, `false` or exception removes client from graph
- **Warning:** Must be realtime-safe (no allocations, blocking, or I/O)

### JackShutdownCallback

Called when the JACK server shuts down the client.

```java
public interface JackShutdownCallback {
    void clientShutdown(JackClient client);
}
```

### JackXrunCallback

Called when an xrun (buffer underrun/overrun) occurs.

```java
public interface JackXrunCallback {
    void xrunOccured(JackClient client);
}
```

### JackBufferSizeCallback

Called when buffer size changes. Process cycle is suspended during this callback.

```java
public interface JackBufferSizeCallback {
    void buffersizeChanged(JackClient client, int buffersize);
}
```

### JackSampleRateCallback

Called when sample rate changes.

```java
public interface JackSampleRateCallback {
    void sampleRateChanged(JackClient client, int sampleRate);
}
```

### JackGraphOrderCallback

Called when the processing graph is reordered.

```java
public interface JackGraphOrderCallback {
    void graphOrderChanged(JackClient invokingClient);
}
```

### JackClientRegistrationCallback

Called when clients are registered or unregistered.

```java
public interface JackClientRegistrationCallback {
    void clientRegistered(JackClient invokingClient, String clientName);
    void clientUnregistered(JackClient invokingClient, String clientName);
}
```

### JackPortRegistrationCallback

Called when ports are registered or unregistered.

```java
public interface JackPortRegistrationCallback {
    void portRegistered(JackClient client, String portFullName);
    void portUnregistered(JackClient client, String portFullName);
}
```

Port name format: `clientName:portName`

### JackPortConnectCallback

Called when ports are connected or disconnected.

```java
public interface JackPortConnectCallback {
    void portsConnected(JackClient client, String portName1, String portName2);
    void portsDisconnected(JackClient client, String portName1, String portName2);
}
```

### JackTimebaseCallback

Called for timebase master to update extended position info.

```java
public interface JackTimebaseCallback {
    void updatePosition(JackClient invokingClient, 
                       JackTransportState state,
                       int nframes, 
                       JackPosition position, 
                       boolean newPosition);
}
```

**Warning:** This is a realtime function.

### JackSyncCallback

For slow-sync clients, called before `process()` when transport state changes.

```java
public interface JackSyncCallback {
    boolean syncPosition(JackClient client, 
                        JackPosition position, 
                        JackTransportState state);
}
```

- **Returns:** `true` when client is ready to roll

---

## Usage Examples

### Basic Audio Client

```java
import org.jaudiolibs.jnajack.*;
import java.nio.FloatBuffer;
import java.util.EnumSet;

public class BasicAudioClient {
    public static void main(String[] args) throws JackException {
        // 1. Get the singleton Jack instance
        Jack jack = Jack.getInstance();

        // 2. Open a client
        EnumSet<JackStatus> status = EnumSet.noneOf(JackStatus.class);
        JackClient client = jack.openClient("MyClient", 
            EnumSet.of(JackOptions.JackNoStartServer), 
            status);

        // 3. Register ports
        JackPort inputPort = client.registerPort("input", 
            JackPortType.AUDIO, 
            JackPortFlags.JackPortIsInput);
        JackPort outputPort = client.registerPort("output", 
            JackPortType.AUDIO, 
            JackPortFlags.JackPortIsOutput);

        // 4. Set callbacks (BEFORE activation)
        client.setProcessCallback((c, nframes) -> {
            FloatBuffer in = inputPort.getFloatBuffer();
            FloatBuffer out = outputPort.getFloatBuffer();
            out.put(in);  // Pass-through
            return true;
        });

        client.onShutdown(c -> {
            System.out.println("JACK server shut down");
        });

        // 5. Activate the client
        client.activate();

        // 6. Connect to physical ports (optional)
        String[] physicalOutputs = jack.getPorts(client, null, JackPortType.AUDIO,
            EnumSet.of(JackPortFlags.JackPortIsInput, JackPortFlags.JackPortIsPhysical));
        if (physicalOutputs.length > 0) {
            jack.connect(client, outputPort.getName(), physicalOutputs[0]);
        }

        // ... application runs ...

        // 7. Cleanup
        client.deactivate();
        client.close();
    }
}
```

### Sine Wave Generator

```java
client.setProcessCallback((c, nframes) -> {
    FloatBuffer out = outputPort.getFloatBuffer();
    float sampleRate = client.getSampleRate();
    float frequency = 440.0f;  // A4
    
    for (int i = 0; i < nframes; i++) {
        float sample = (float) Math.sin(2 * Math.PI * frequency * phase);
        out.put(sample * 0.5f);  // 50% volume
        phase += 1.0 / sampleRate;
        if (phase >= 1.0) phase -= 1.0;
    }
    return true;
});
```

### MIDI Processing

```java
JackPort midiIn = client.registerPort("midi_in", JackPortType.MIDI, 
    JackPortFlags.JackPortIsInput);
JackPort midiOut = client.registerPort("midi_out", JackPortType.MIDI, 
    JackPortFlags.JackPortIsOutput);

JackMidi.Event event = new JackMidi.Event();  // Reuse for allocation-free access

client.setProcessCallback((c, nframes) -> {
    // Clear output buffer at start of each cycle
    JackMidi.clearBuffer(midiOut);
    
    // Process input events
    int eventCount = JackMidi.getEventCount(midiIn);
    for (int i = 0; i < eventCount; i++) {
        JackMidi.eventGet(event, midiIn, i);
        
        int time = event.time();
        int size = event.size();
        
        // Zero-copy access to MIDI data
        ByteBuffer data = event.asByteBuffer();
        
        // Example: transpose note-on/note-off events up by an octave
        if (size >= 3) {
            byte status = data.get(0);
            if ((status & 0xF0) == 0x90 || (status & 0xF0) == 0x80) {
                byte note = (byte) Math.min(127, data.get(1) + 12);
                byte[] newEvent = {status, note, data.get(2)};
                JackMidi.eventWrite(midiOut, time, newEvent, 3);
                continue;
            }
        }
        
        // Pass through other events unchanged
        byte[] bytes = new byte[size];
        event.read(bytes);
        JackMidi.eventWrite(midiOut, time, bytes, size);
    }
    return true;
});
```

### Transport Control

```java
JackPosition position = new JackPosition();

// Query transport state
JackTransportState state = client.transportQuery(position);
if (state == JackTransportState.JackTransportRolling) {
    int currentFrame = position.getFrame();
    
    if (position.isValid(JackPositionBits.JackPositionBBT)) {
        double bpm = position.getBeatsPerMinute();
        int bar = position.getBar();
        int beat = position.getBeat();
        int tick = position.getTick();
        System.out.printf("Bar %d, Beat %d, Tick %d @ %.1f BPM%n", 
            bar, beat, tick, bpm);
    }
}

// Control transport
client.transportStart();
client.transportStop();
client.transportLocate(44100);  // Jump to frame 44100
```

### Timebase Master

```java
client.setTimebaseCallback((c, state, nframes, pos, newPos) -> {
    if (newPos) {
        // Initialize position
        pos.setValidBits(JackPositionBits.JackPositionBBT.getIntValue());
        pos.setBeatsPerMinute(120.0);
        pos.setBeatsPerBar(4.0f);
        pos.setBeatType(4.0f);
        pos.setTicksPerBeat(1920.0);
        pos.setBar(1);
        pos.setBeat(1);
        pos.setTick(0);
        pos.setBarStartTick(0.0);
    } else {
        // Update position as transport rolls
        double ticksPerFrame = pos.getBeatsPerMinute() * pos.getTicksPerBeat() 
            / (60.0 * pos.getFrameRate());
        pos.addToTick((int)(nframes * ticksPerFrame));
        
        // Handle tick overflow to next beat
        while (pos.getTick() >= pos.getTicksPerBeat()) {
            pos.subtractFromTick((int)pos.getTicksPerBeat());
            pos.incrementBeat();
            
            // Handle beat overflow to next bar
            if (pos.getBeat() > pos.getBeatsPerBar()) {
                pos.setBeat(1);
                pos.incrementBar();
                pos.setBarStartTick(pos.getBarStartTick() + 
                    pos.getBeatsPerBar() * pos.getTicksPerBeat());
            }
        }
    }
}, false);  // false = unconditional (become timebase master immediately)
```

### Thread Communication with Ringbuffer

```java
// Create ringbuffer for GUI-to-audio thread communication
JackRingbuffer ringbuffer = jack.createRingbuffer(65536);

// Writer thread (GUI/main thread)
public void sendControlMessage(byte[] data) {
    if (ringbuffer.getWriteSpace() >= data.length) {
        ringbuffer.write(data, 0, data.length);
    }
}

// Reader thread (audio process callback - allocation-free)
ByteBuffer readBuffer = ByteBuffer.allocateDirect(1024);

client.setProcessCallback((c, nframes) -> {
    while (ringbuffer.getReadSpace() >= 4) {  // Assuming 4-byte messages
        readBuffer.clear();
        ringbuffer.read(readBuffer, 4);
        readBuffer.flip();
        // Process message...
    }
    // ... process audio ...
    return true;
});

// Cleanup when done
ringbuffer.free();
```

### Monitoring Port Connections

```java
client.setPortConnectCallback(new JackPortConnectCallback() {
    @Override
    public void portsConnected(JackClient c, String port1, String port2) {
        System.out.println("Connected: " + port1 + " -> " + port2);
    }
    
    @Override
    public void portsDisconnected(JackClient c, String port1, String port2) {
        System.out.println("Disconnected: " + port1 + " -> " + port2);
    }
});

client.setPortRegistrationCallback(new JackPortRegistrationCallback() {
    @Override
    public void portRegistered(JackClient c, String portName) {
        System.out.println("Port registered: " + portName);
    }
    
    @Override
    public void portUnregistered(JackClient c, String portName) {
        System.out.println("Port unregistered: " + portName);
    }
});
```

---

## Realtime Considerations

The process callback runs in the JACK realtime thread. Code in this callback **must not**:

- Allocate memory (`new`, `malloc`)
- Perform I/O operations (file, network, console)
- Call blocking functions (`sleep`, `wait`, locks, synchronized)
- Use `printf`, `System.out.println`, logging

### Allocation-Free Operations

The library provides allocation-free variants for realtime-safe code:

| Allocating Version | Allocation-Free Version |
|-------------------|------------------------|
| `JackPosition.getValid()` | `JackPosition.getValidBits()` |
| `JackPosition.setValid(EnumSet)` | `JackPosition.setValidBits(int)` |
| `JackPosition.setValid(bit)` | `JackPosition.isValid(bit)` (for checking) |
| `JackRingbuffer.read(byte[], ...)` | `JackRingbuffer.read(ByteBuffer, ...)` |
| `JackRingbuffer.write(byte[], ...)` | `JackRingbuffer.write(ByteBuffer, ...)` |
| `JackRingbuffer.getReadVector()` | `JackRingbuffer.getReadVectorRT()` |
| `JackRingbuffer.getWriteVector()` | `JackRingbuffer.getWriteVectorRT()` |
| `JackMidi.Event.read(byte[])` | `JackMidi.Event.asByteBuffer()` |
| `JackMidi.eventWrite(..., byte[], ...)` | `JackMidi.eventWrite(..., ByteBuffer, ...)` |

### Best Practices

1. **Pre-allocate buffers** before activating the client
2. **Reuse objects** like `JackMidi.Event` and `JackPosition`
3. **Use direct ByteBuffers** allocated outside the process callback
4. **Use the RT variants** (`getReadVectorRT()`, etc.) in process callbacks
5. **Use ringbuffers** for communication between threads

---

## Platform Notes

### Linux

Install JACK development libraries:
```bash
# Debian/Ubuntu
sudo apt-get install libjack-jackd2-dev

# Fedora
sudo dnf install jack-audio-connection-kit-devel

# Arch
sudo pacman -S jack2
```

### macOS

Install JACK via Homebrew:
```bash
brew install jack
```

Or download from [jackaudio.org](http://jackaudio.org/).

### Windows

Download and install JACK from [jackaudio.org](http://jackaudio.org/).

### Library Loading

JNAJack loads `libjack` (or `libjack64` on 64-bit systems) from the system library path.

### System Properties

| Property | Default | Description |
|----------|---------|-------------|
| `jnajack.disable-cti` | `false` | Disable CallbackThreadInitializer optimization |

---

## Error Handling

All JACK operations that can fail throw `JackException`. Always wrap initialization in try-catch:

```java
try {
    Jack jack = Jack.getInstance();
    JackClient client = jack.openClient("MyClient", 
        EnumSet.of(JackOptions.JackNoStartServer),
        status);
    
    if (status.contains(JackStatus.JackNameNotUnique)) {
        System.out.println("Client name was modified to: " + client.getName());
    }
    
} catch (JackException e) {
    if (e.getMessage().contains("JackServerFailed")) {
        System.err.println("JACK server is not running");
    } else {
        System.err.println("JACK error: " + e.getMessage());
    }
}
```

Check the `status` EnumSet after `openClient()` for non-fatal issues like name modification.

---

## Version History

- **1.5.1** - Current version
- Requires JNA 5.0.0+
