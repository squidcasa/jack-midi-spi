# Java MIDI SPI Provider Implementation Guide

This document provides comprehensive reference documentation for implementers of new MIDI
backends using the Java Sound `javax.sound.midi.spi` Service Provider Interface (SPI).

## Table of Contents

1. [Overview](#overview)
2. [SPI Architecture](#spi-architecture)
3. [MidiDeviceProvider](#midideviceprovider)
4. [MidiFileReader](#midifilereader)
5. [MidiFileWriter](#midifilewriter)
6. [SoundbankReader](#soundbankreader)
7. [Core Interfaces for Device Providers](#core-interfaces-for-device-providers)
8. [Service Registration](#service-registration)
9. [Implementation Patterns](#implementation-patterns)
10. [Configuration and Properties](#configuration-and-properties)
11. [Best Practices](#best-practices)
12. [Complete Implementation Examples](#complete-implementation-examples)

---

## Overview

The Java MIDI SPI allows third parties to extend Java's MIDI capabilities by providing:

- **Custom MIDI devices** (synthesizers, sequencers, MIDI ports)
- **Custom MIDI file format readers**
- **Custom MIDI file format writers**
- **Custom soundbank file readers**

All SPI classes are in the `javax.sound.midi.spi` package and are loaded via the Java
`ServiceLoader` mechanism.

### Provider Types

| SPI Class | Purpose | Package |
|-----------|---------|---------|
| `MidiDeviceProvider` | Factory for MIDI devices | `javax.sound.midi.spi` |
| `MidiFileReader` | Reads MIDI files into `Sequence` objects | `javax.sound.midi.spi` |
| `MidiFileWriter` | Writes `Sequence` objects to MIDI file format | `javax.sound.midi.spi` |
| `SoundbankReader` | Reads soundbank files for synthesizers | `javax.sound.midi.spi` |

---

## SPI Architecture

### Service Loading Chain

```
MidiSystem (facade)
    |
    +---> JDK13Services.getProviders()
              |
              +---> JSSecurityManager.getProviders()
                        |
                        +---> ServiceLoader.load(providerClass).iterator()
```

When an application calls `MidiSystem.getMidiDeviceInfo()`, `MidiSystem.getSequence()`,
etc., the system queries all registered providers to fulfill the request.

### Provider Priority

Providers are loaded via `ServiceLoader` and added in reverse order. The last provider
added has the highest priority. If multiple providers can handle a request, they are
tried in order until one succeeds.

---

## MidiDeviceProvider

### Purpose

A `MidiDeviceProvider` is a factory for MIDI devices such as synthesizers, sequencers,
and hardware MIDI ports.

### Abstract Methods to Implement

```java
public abstract class MidiDeviceProvider {

    /**
     * Returns information about all devices this provider supports.
     * @return array of MidiDevice.Info objects (never null, but may be empty)
     */
    public abstract MidiDevice.Info[] getDeviceInfo();

    /**
     * Returns a device instance for the specified info.
     * @param info device info object (must not be null)
     * @return the requested MidiDevice
     * @throws IllegalArgumentException if info is not supported
     * @throws NullPointerException if info is null
     */
    public abstract MidiDevice getDevice(MidiDevice.Info info);
}
```

### Inherited Method (can be overridden)

```java
/**
 * Tests if this provider supports the specified device.
 * Default implementation checks if info.equals() any element from getDeviceInfo().
 */
public boolean isDeviceSupported(final MidiDevice.Info info) {
    return Arrays.stream(getDeviceInfo()).anyMatch(info::equals);
}
```

### MidiDevice.Info Class

Every device must have an associated `MidiDevice.Info` object. You must subclass this:

```java
public class MidiDevice.Info {
    /**
     * Creates device information.
     * @param name the device name
     * @param vendor the vendor/manufacturer name
     * @param description a description of the device
     * @param version version information
     */
    protected Info(String name, String vendor, String description, String version);

    // Final getters - cannot be overridden
    public final String getName();
    public final String getVendor();
    public final String getDescription();
    public final String getVersion();

    // Uses identity for equals/hashCode (final methods)
    public final boolean equals(Object obj);
    public final int hashCode();
    public final String toString();
}
```

**Important**: `equals()` and `hashCode()` are final and use object identity. This means
each `Info` instance is unique. For software devices with a single instance, use a
static `Info` object.

### Example Implementation: Simple Device Provider

```java
package com.example.midi;

import java.util.Objects;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.spi.MidiDeviceProvider;

public final class MyMidiDeviceProvider extends MidiDeviceProvider {

    // Static device info for a single-device provider
    private static final MidiDevice.Info INFO = new MyDeviceInfo();

    @Override
    public MidiDevice.Info[] getDeviceInfo() {
        return new MidiDevice.Info[] { INFO };
    }

    @Override
    public MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info);
        if (INFO.equals(info)) {
            // Create new instance each time (typical for synthesizers/sequencers)
            return new MyMidiDevice();
        }
        throw new IllegalArgumentException(
            String.format("MidiDevice %s not supported by this provider", info));
    }

    // Custom Info subclass
    private static final class MyDeviceInfo extends MidiDevice.Info {
        MyDeviceInfo() {
            super("My MIDI Device",         // name
                  "My Company",             // vendor
                  "Custom MIDI synthesizer", // description
                  "1.0");                   // version
        }
    }
}
```

### Example Implementation: Multi-Device Provider (Hardware)

For providers that enumerate hardware devices:

```java
package com.example.midi;

import java.util.Objects;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.spi.MidiDeviceProvider;

public abstract class AbstractHardwareMidiProvider extends MidiDeviceProvider {

    private Info[] infoCache;
    private MidiDevice[] deviceCache;

    protected synchronized void readDeviceInfos() {
        int numDevices = getNumDevices();
        if (infoCache == null || infoCache.length != numDevices) {
            infoCache = new Info[numDevices];
            deviceCache = new MidiDevice[numDevices];
            for (int i = 0; i < numDevices; i++) {
                infoCache[i] = createInfo(i);
            }
        }
    }

    @Override
    public final MidiDevice.Info[] getDeviceInfo() {
        readDeviceInfos();
        MidiDevice.Info[] result = new MidiDevice.Info[infoCache.length];
        System.arraycopy(infoCache, 0, result, 0, infoCache.length);
        return result;
    }

    @Override
    public final MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info);
        if (info instanceof Info) {
            readDeviceInfos();
            Info myInfo = (Info) info;
            int index = myInfo.getIndex();
            if (index >= 0 && index < deviceCache.length
                    && infoCache[index] == info) {
                if (deviceCache[index] == null) {
                    deviceCache[index] = createDevice(myInfo);
                }
                return deviceCache[index];
            }
        }
        throw new IllegalArgumentException(
            String.format("MidiDevice %s not supported by this provider", info));
    }

    // Abstract methods for subclasses
    protected abstract int getNumDevices();
    protected abstract Info createInfo(int index);
    protected abstract MidiDevice createDevice(Info info);

    // Extended Info class with device index
    protected static class Info extends MidiDevice.Info {
        private int index;

        protected Info(String name, String vendor, String description,
                      String version, int index) {
            super(name, vendor, description, version);
            this.index = index;
        }

        public int getIndex() { return index; }
        public void setIndex(int index) { this.index = index; }
    }
}
```

---

## MidiFileReader

### Purpose

A `MidiFileReader` reads MIDI file data and produces `MidiFileFormat` and `Sequence`
objects.

### Abstract Methods to Implement

```java
public abstract class MidiFileReader {

    // Get file format from various sources
    public abstract MidiFileFormat getMidiFileFormat(InputStream stream)
            throws InvalidMidiDataException, IOException;

    public abstract MidiFileFormat getMidiFileFormat(URL url)
            throws InvalidMidiDataException, IOException;

    public abstract MidiFileFormat getMidiFileFormat(File file)
            throws InvalidMidiDataException, IOException;

    // Get MIDI sequence from various sources
    public abstract Sequence getSequence(InputStream stream)
            throws InvalidMidiDataException, IOException;

    public abstract Sequence getSequence(URL url)
            throws InvalidMidiDataException, IOException;

    public abstract Sequence getSequence(File file)
            throws InvalidMidiDataException, IOException;
}
```

### Stream Marking Requirement

**Critical**: When reading from `InputStream`, the reader must:
1. Call `stream.mark()` before reading
2. Read only enough data to determine if the format is supported
3. Call `stream.reset()` if the format is not supported
4. Throw `InvalidMidiDataException` if the format is definitely not MIDI

This allows multiple readers to attempt parsing the same stream.

### Example Implementation

```java
package com.example.midi;

import java.io.*;
import java.net.URL;
import javax.sound.midi.*;
import javax.sound.midi.spi.MidiFileReader;

public final class MyMidiFileReader extends MidiFileReader {

    private static final int MARK_LIMIT = 512;
    private static final int MY_FILE_MAGIC = 0x4D594D44; // "MYMD"

    @Override
    public MidiFileFormat getMidiFileFormat(InputStream stream)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(stream, "stream");

        stream.mark(MARK_LIMIT);
        try {
            DataInputStream dis = new DataInputStream(stream);
            int magic = dis.readInt();
            if (magic != MY_FILE_MAGIC) {
                throw new InvalidMidiDataException("Not a MyMidi file");
            }

            // Parse header and return format
            int type = dis.readShort();
            int tracks = dis.readShort();
            int resolution = dis.readShort();

            return new MidiFileFormat(type, Sequence.PPQ, resolution,
                                      MidiFileFormat.UNKNOWN_LENGTH,
                                      MidiFileFormat.UNKNOWN_LENGTH);
        } finally {
            stream.reset();
        }
    }

    @Override
    public MidiFileFormat getMidiFileFormat(URL url)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(url, "url");
        try (InputStream is = url.openStream();
             BufferedInputStream bis = new BufferedInputStream(is)) {
            return getMidiFileFormat(bis);
        }
    }

    @Override
    public MidiFileFormat getMidiFileFormat(File file)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(file, "file");
        try (InputStream is = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(is)) {
            return getMidiFileFormat(bis);
        }
    }

    @Override
    public Sequence getSequence(InputStream stream)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(stream, "stream");

        // Parse the file format first
        MidiFileFormat format = getMidiFileFormat(stream);

        // Now parse the full file
        Sequence sequence = new Sequence(format.getDivisionType(),
                                          format.getResolution());

        // ... parse tracks and add events ...

        return sequence;
    }

    @Override
    public Sequence getSequence(URL url)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(url, "url");
        try (InputStream is = url.openStream();
             BufferedInputStream bis = new BufferedInputStream(is)) {
            return getSequence(bis);
        }
    }

    @Override
    public Sequence getSequence(File file)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(file, "file");
        try (InputStream is = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(is)) {
            return getSequence(bis);
        }
    }
}
```

---

## MidiFileWriter

### Purpose

A `MidiFileWriter` writes MIDI `Sequence` objects to output streams or files.

### Abstract Methods to Implement

```java
public abstract class MidiFileWriter {

    /**
     * Returns all file types this writer can produce.
     * @return array of file type integers (0, 1, 2 for standard MIDI)
     */
    public abstract int[] getMidiFileTypes();

    /**
     * Returns file types that can be written from the given sequence.
     * @param sequence the sequence to be written
     * @return array of supported file types for this sequence
     * @throws NullPointerException if sequence is null
     */
    public abstract int[] getMidiFileTypes(Sequence sequence);

    /**
     * Writes the sequence to an output stream.
     * @return number of bytes written
     * @throws IOException on I/O error
     * @throws IllegalArgumentException if fileType is not supported
     * @throws NullPointerException if in or out is null
     */
    public abstract int write(Sequence in, int fileType, OutputStream out)
            throws IOException;

    /**
     * Writes the sequence to a file.
     * @return number of bytes written
     * @throws IOException on I/O error
     * @throws IllegalArgumentException if fileType is not supported
     * @throws NullPointerException if in or out is null
     */
    public abstract int write(Sequence in, int fileType, File out)
            throws IOException;
}
```

### Inherited Methods (can be overridden)

```java
// Check if a file type is generally supported
public boolean isFileTypeSupported(int fileType);

// Check if a file type is supported for a specific sequence
public boolean isFileTypeSupported(int fileType, Sequence sequence);
```

### MIDI File Types

Standard MIDI file types:
- **Type 0**: Single track containing all events
- **Type 1**: Multiple tracks, all played simultaneously (tempo track first)
- **Type 2**: Multiple independent single-track sequences (rarely used)

### Example Implementation

```java
package com.example.midi;

import java.io.*;
import java.util.Objects;
import javax.sound.midi.*;
import javax.sound.midi.spi.MidiFileWriter;

public final class MyMidiFileWriter extends MidiFileWriter {

    private static final int MIDI_TYPE_0 = 0;
    private static final int MIDI_TYPE_1 = 1;
    private static final int[] SUPPORTED_TYPES = { MIDI_TYPE_0, MIDI_TYPE_1 };

    @Override
    public int[] getMidiFileTypes() {
        return SUPPORTED_TYPES.clone();
    }

    @Override
    public int[] getMidiFileTypes(Sequence sequence) {
        Objects.requireNonNull(sequence, "sequence");
        Track[] tracks = sequence.getTracks();
        if (tracks.length == 1) {
            return new int[] { MIDI_TYPE_0, MIDI_TYPE_1 };
        } else if (tracks.length > 1) {
            return new int[] { MIDI_TYPE_1 };
        }
        return new int[0];
    }

    @Override
    public int write(Sequence in, int fileType, OutputStream out)
            throws IOException {
        Objects.requireNonNull(in, "sequence");
        Objects.requireNonNull(out, "outputStream");

        if (!isFileTypeSupported(fileType, in)) {
            throw new IllegalArgumentException(
                "File type " + fileType + " not supported for this sequence");
        }

        DataOutputStream dos = new DataOutputStream(out);
        int bytesWritten = 0;

        // Write header chunk
        bytesWritten += writeHeader(dos, in, fileType);

        // Write track chunks
        for (Track track : in.getTracks()) {
            bytesWritten += writeTrack(dos, track);
        }

        return bytesWritten;
    }

    @Override
    public int write(Sequence in, int fileType, File out) throws IOException {
        Objects.requireNonNull(in, "sequence");
        Objects.requireNonNull(out, "file");

        try (FileOutputStream fos = new FileOutputStream(out)) {
            return write(in, fileType, fos);
        }
    }

    private int writeHeader(DataOutputStream dos, Sequence seq, int type)
            throws IOException {
        // Implementation details...
        return 14; // header size
    }

    private int writeTrack(DataOutputStream dos, Track track)
            throws IOException {
        // Implementation details...
        return 0;
    }
}
```

---

## SoundbankReader

### Purpose

A `SoundbankReader` reads soundbank files (such as SoundFont SF2 or DLS files) and
produces `Soundbank` objects that can be loaded into a `Synthesizer`.

### Abstract Methods to Implement

```java
public abstract class SoundbankReader {

    /**
     * Returns a Soundbank from the URL, or null if format is not recognized.
     * @throws InvalidMidiDataException if data is recognized but invalid
     * @throws IOException on I/O error
     * @throws NullPointerException if url is null
     */
    public abstract Soundbank getSoundbank(URL url)
            throws InvalidMidiDataException, IOException;

    /**
     * Returns a Soundbank from the stream, or null if format is not recognized.
     * Must support stream marking/resetting.
     */
    public abstract Soundbank getSoundbank(InputStream stream)
            throws InvalidMidiDataException, IOException;

    /**
     * Returns a Soundbank from the file, or null if format is not recognized.
     */
    public abstract Soundbank getSoundbank(File file)
            throws InvalidMidiDataException, IOException;
}
```

### Return Value Convention

**Important difference from MidiFileReader**: SoundbankReader should return `null`
(not throw an exception) if the file format is not recognized. This allows the system
to try multiple readers without exception overhead.

### Example Implementation

```java
package com.example.midi;

import java.io.*;
import java.net.URL;
import java.util.Objects;
import javax.sound.midi.*;
import javax.sound.midi.spi.SoundbankReader;

public final class MySoundbankReader extends SoundbankReader {

    private static final int MARK_LIMIT = 512;

    @Override
    public Soundbank getSoundbank(URL url)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(url, "url");
        try {
            return new MySoundbank(url);
        } catch (IOException e) {
            // Not our format
            return null;
        }
    }

    @Override
    public Soundbank getSoundbank(InputStream stream)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(stream, "stream");
        try {
            stream.mark(MARK_LIMIT);
            return new MySoundbank(stream);
        } catch (MyFormatException e) {
            // Not our format - reset stream for other readers
            stream.reset();
            return null;
        }
    }

    @Override
    public Soundbank getSoundbank(File file)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(file, "file");
        try {
            return new MySoundbank(file);
        } catch (MyFormatException e) {
            // Not our format
            return null;
        }
    }
}
```

---

## Core Interfaces for Device Providers

When implementing a `MidiDeviceProvider`, the devices you return must implement
appropriate interfaces from `javax.sound.midi`.

### MidiDevice Interface

The base interface for all MIDI devices:

```java
public interface MidiDevice extends AutoCloseable {
    // Device identification
    Info getDeviceInfo();

    // Lifecycle
    void open() throws MidiUnavailableException;
    void close();
    boolean isOpen();

    // Timing
    long getMicrosecondPosition();  // -1 if not supported

    // Connection limits (-1 = unlimited)
    int getMaxReceivers();
    int getMaxTransmitters();

    // Get Receiver/Transmitter instances
    Receiver getReceiver() throws MidiUnavailableException;
    List<Receiver> getReceivers();
    Transmitter getTransmitter() throws MidiUnavailableException;
    List<Transmitter> getTransmitters();
}
```

### Receiver Interface

For devices that receive MIDI messages (synthesizers, MIDI OUT ports):

```java
public interface Receiver extends AutoCloseable {
    /**
     * Send a MIDI message to this receiver.
     * @param message the MIDI message
     * @param timeStamp timestamp in microseconds, or -1 for immediate
     * @throws IllegalStateException if receiver is closed
     */
    void send(MidiMessage message, long timeStamp);

    void close();
}
```

### Transmitter Interface

For devices that send MIDI messages (MIDI IN ports, sequencers):

```java
public interface Transmitter extends AutoCloseable {
    void setReceiver(Receiver receiver);
    Receiver getReceiver();
    void close();
}
```

### Synthesizer Interface

For software or hardware synthesizers:

```java
public interface Synthesizer extends MidiDevice {
    // Polyphony
    int getMaxPolyphony();
    long getLatency();

    // Channels (typically 16)
    MidiChannel[] getChannels();
    VoiceStatus[] getVoiceStatus();

    // Soundbank support
    boolean isSoundbankSupported(Soundbank soundbank);
    Soundbank getDefaultSoundbank();
    Instrument[] getAvailableInstruments();
    Instrument[] getLoadedInstruments();

    // Instrument loading
    boolean loadInstrument(Instrument instrument);
    void unloadInstrument(Instrument instrument);
    boolean loadAllInstruments(Soundbank soundbank);
    void unloadAllInstruments(Soundbank soundbank);
    boolean loadInstruments(Soundbank soundbank, Patch[] patchList);
    void unloadInstruments(Soundbank soundbank, Patch[] patchList);
    boolean remapInstrument(Instrument from, Instrument to);
}
```

### Sequencer Interface

For MIDI sequence playback/recording:

```java
public interface Sequencer extends MidiDevice {
    // Sequence management
    void setSequence(Sequence sequence) throws InvalidMidiDataException;
    void setSequence(InputStream stream) throws IOException, InvalidMidiDataException;
    Sequence getSequence();

    // Playback control
    void start();
    void stop();
    boolean isRunning();

    // Recording
    void startRecording();
    void stopRecording();
    boolean isRecording();
    void recordEnable(Track track, int channel);
    void recordDisable(Track track);

    // Tempo
    float getTempoInBPM();
    void setTempoInBPM(float bpm);
    float getTempoInMPQ();
    void setTempoInMPQ(float mpq);
    float getTempoFactor();
    void setTempoFactor(float factor);

    // Position
    long getTickLength();
    long getTickPosition();
    void setTickPosition(long tick);
    long getMicrosecondLength();
    void setMicrosecondPosition(long microseconds);

    // Synchronization
    void setMasterSyncMode(SyncMode sync);
    SyncMode getMasterSyncMode();
    SyncMode[] getMasterSyncModes();
    void setSlaveSyncMode(SyncMode sync);
    SyncMode getSlaveSyncMode();
    SyncMode[] getSlaveSyncModes();

    // Track control
    void setTrackMute(int track, boolean mute);
    boolean getTrackMute(int track);
    void setTrackSolo(int track, boolean solo);
    boolean getTrackSolo(int track);

    // Event listeners
    boolean addMetaEventListener(MetaEventListener listener);
    void removeMetaEventListener(MetaEventListener listener);
    int[] addControllerEventListener(ControllerEventListener listener, int[] controllers);
    int[] removeControllerEventListener(ControllerEventListener listener, int[] controllers);

    // Looping
    void setLoopStartPoint(long tick);
    long getLoopStartPoint();
    void setLoopEndPoint(long tick);
    long getLoopEndPoint();
    void setLoopCount(int count);
    int getLoopCount();

    int LOOP_CONTINUOUSLY = -1;
}
```

### Soundbank Interface

For collections of instruments:

```java
public interface Soundbank {
    String getName();
    String getVersion();
    String getVendor();
    String getDescription();
    SoundbankResource[] getResources();
    Instrument[] getInstruments();
    Instrument getInstrument(Patch patch);
}
```

---

## Service Registration

### Module System (Java 9+)

In your `module-info.java`:

```java
module com.example.midi {
    requires java.desktop;

    // Register your providers
    provides javax.sound.midi.spi.MidiDeviceProvider with
        com.example.midi.MyMidiDeviceProvider;

    provides javax.sound.midi.spi.MidiFileReader with
        com.example.midi.MyMidiFileReader;

    provides javax.sound.midi.spi.MidiFileWriter with
        com.example.midi.MyMidiFileWriter;

    provides javax.sound.midi.spi.SoundbankReader with
        com.example.midi.MySoundbankReader;
}
```

### Classpath (Pre-Java 9 or Non-Modular)

Create service provider configuration files in `META-INF/services/`:

**File**: `META-INF/services/javax.sound.midi.spi.MidiDeviceProvider`
```
com.example.midi.MyMidiDeviceProvider
```

**File**: `META-INF/services/javax.sound.midi.spi.MidiFileReader`
```
com.example.midi.MyMidiFileReader
```

**File**: `META-INF/services/javax.sound.midi.spi.MidiFileWriter`
```
com.example.midi.MyMidiFileWriter
```

**File**: `META-INF/services/javax.sound.midi.spi.SoundbankReader`
```
com.example.midi.MySoundbankReader
```

### Packaging

1. Compile your provider classes
2. Create service configuration files
3. Package everything in a JAR:

```
mymiidi-provider.jar
  |-- com/
  |   +-- example/
  |       +-- midi/
  |           +-- MyMidiDeviceProvider.class
  |           +-- MyMidiDevice.class
  |           +-- ...
  |-- META-INF/
  |   +-- services/
  |       +-- javax.sound.midi.spi.MidiDeviceProvider
  |-- module-info.class (optional, for Java 9+)
```

---

## Implementation Patterns

### Pattern 1: Single Software Device Provider

For a software synthesizer or sequencer that has only one instance type:

```java
public final class MySynthesizerProvider extends MidiDeviceProvider {

    @Override
    public MidiDevice.Info[] getDeviceInfo() {
        return new MidiDevice.Info[] { MySynthesizer.INFO };
    }

    @Override
    public MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info);
        if (MySynthesizer.INFO.equals(info)) {
            return new MySynthesizer();  // New instance each time
        }
        throw new IllegalArgumentException(
            "MidiDevice " + info + " not supported by this provider");
    }
}
```

### Pattern 2: Hardware Device Enumeration

For providers that enumerate native/hardware devices:

```java
public abstract class HardwareMidiProvider extends MidiDeviceProvider {

    private volatile DeviceInfo[] cachedInfos;
    private volatile MidiDevice[] cachedDevices;

    protected abstract int nativeGetNumDevices();
    protected abstract String nativeGetName(int index);
    protected abstract String nativeGetVendor(int index);
    protected abstract MidiDevice nativeCreateDevice(int index);

    private synchronized void refreshCache() {
        int count = nativeGetNumDevices();
        if (cachedInfos == null || cachedInfos.length != count) {
            cachedInfos = new DeviceInfo[count];
            cachedDevices = new MidiDevice[count];
            for (int i = 0; i < count; i++) {
                cachedInfos[i] = new DeviceInfo(
                    nativeGetName(i),
                    nativeGetVendor(i),
                    "Hardware MIDI Device",
                    "1.0",
                    i
                );
            }
        }
    }

    @Override
    public MidiDevice.Info[] getDeviceInfo() {
        refreshCache();
        return cachedInfos.clone();
    }

    @Override
    public MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info);
        if (info instanceof DeviceInfo) {
            refreshCache();
            DeviceInfo di = (DeviceInfo) info;
            int index = di.index;
            if (index >= 0 && index < cachedDevices.length) {
                if (cachedDevices[index] == null) {
                    cachedDevices[index] = nativeCreateDevice(index);
                }
                return cachedDevices[index];
            }
        }
        throw new IllegalArgumentException("Device not supported: " + info);
    }

    static class DeviceInfo extends MidiDevice.Info {
        final int index;
        DeviceInfo(String name, String vendor, String desc, String ver, int idx) {
            super(name, vendor, desc, ver);
            this.index = idx;
        }
    }
}
```

### Pattern 3: Soundbank Reader with Format Detection

```java
public final class MySoundbankReader extends SoundbankReader {

    private static final int MAGIC = 0x4D594242; // "MYBB"
    private static final int MARK_LIMIT = 8;

    @Override
    public Soundbank getSoundbank(InputStream stream)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(stream);

        // Mark stream before reading
        stream.mark(MARK_LIMIT);

        try {
            DataInputStream dis = new DataInputStream(stream);
            int magic = dis.readInt();

            if (magic != MAGIC) {
                // Not our format - reset and return null
                stream.reset();
                return null;
            }

            // Reset to beginning and parse full file
            stream.reset();
            return parseSoundbank(stream);

        } catch (IOException e) {
            // Try to reset stream for other readers
            try {
                stream.reset();
            } catch (IOException ignored) {}
            return null;
        }
    }

    @Override
    public Soundbank getSoundbank(URL url)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(url);
        try {
            return new MySoundbank(url);
        } catch (IOException e) {
            return null;  // Not our format
        }
    }

    @Override
    public Soundbank getSoundbank(File file)
            throws InvalidMidiDataException, IOException {
        Objects.requireNonNull(file);
        try {
            return new MySoundbank(file);
        } catch (IOException e) {
            return null;  // Not our format
        }
    }

    private Soundbank parseSoundbank(InputStream stream) throws IOException {
        // Full parsing implementation...
        return new MySoundbank(stream);
    }
}
```

---

## Configuration and Properties

### System Properties

Users can specify default providers and devices via system properties:

| Property | Purpose |
|----------|---------|
| `javax.sound.midi.Receiver` | Default MIDI receiver |
| `javax.sound.midi.Transmitter` | Default MIDI transmitter |
| `javax.sound.midi.Sequencer` | Default sequencer |
| `javax.sound.midi.Synthesizer` | Default synthesizer |

**Property format**: `providerClassName#deviceName`

Examples:
```
-Djavax.sound.midi.Synthesizer=com.example.midi.MySynthProvider#MySynth
-Djavax.sound.midi.Receiver=com.example.midi.MyMidiOutProvider
```

### Properties File

Users can also configure defaults in `$JAVA_HOME/conf/sound.properties`:

```properties
javax.sound.midi.Receiver=com.example.midi.MyMidiOutProvider#MyMIDI
javax.sound.midi.Synthesizer=com.example.midi.MySynthProvider#MySynth
```

---

## Best Practices

### 1. Null Argument Handling

Always validate null arguments:

```java
public MidiDevice getDevice(MidiDevice.Info info) {
    Objects.requireNonNull(info);
    // ...
}
```

### 2. Exception Handling

Use the utility method pattern for consistent exceptions:

```java
// In your provider
private static RuntimeException unsupportedDevice(MidiDevice.Info info) {
    return new IllegalArgumentException(
        String.format("MidiDevice %s not supported by this provider", info));
}
```

### 3. Thread Safety

Device providers may be called from multiple threads. Use proper synchronization:

```java
private volatile MidiDevice.Info[] infoCache;

public synchronized MidiDevice.Info[] getDeviceInfo() {
    if (infoCache == null) {
        infoCache = loadDeviceInfos();
    }
    return infoCache.clone();
}
```

### 4. Resource Management

Devices should properly manage resources:

```java
public class MyMidiDevice implements MidiDevice {
    private boolean open = false;
    private final List<Receiver> receivers = new ArrayList<>();

    @Override
    public synchronized void open() throws MidiUnavailableException {
        if (!open) {
            // Acquire resources
            open = true;
        }
    }

    @Override
    public synchronized void close() {
        if (open) {
            // Close all receivers/transmitters
            for (Receiver r : new ArrayList<>(receivers)) {
                r.close();
            }
            receivers.clear();
            // Release resources
            open = false;
        }
    }
}
```

### 5. Stream Handling in Readers

Always use buffered streams and handle marking properly:

```java
public Sequence getSequence(URL url) throws InvalidMidiDataException, IOException {
    try (InputStream is = url.openStream();
         BufferedInputStream bis = new BufferedInputStream(is, 1024)) {
        return getSequence(bis);
    }
}
```

### 6. Device Info Identity

Remember that `MidiDevice.Info.equals()` uses object identity:

```java
// Good: Use static instance for single-device providers
private static final MidiDevice.Info INFO = new MyDeviceInfo();

// Bad: Creating new Info for each call breaks equals()
public MidiDevice.Info[] getDeviceInfo() {
    return new MidiDevice.Info[] { new MyDeviceInfo() }; // Wrong!
}
```

---

## Complete Implementation Examples

### Complete Synthesizer Provider

```java
// === MySynthesizerProvider.java ===
package com.example.midi;

import java.util.Objects;
import javax.sound.midi.*;
import javax.sound.midi.spi.MidiDeviceProvider;

public final class MySynthesizerProvider extends MidiDeviceProvider {

    @Override
    public MidiDevice.Info[] getDeviceInfo() {
        return new MidiDevice.Info[] { MySynthesizer.INFO };
    }

    @Override
    public MidiDevice getDevice(MidiDevice.Info info) {
        Objects.requireNonNull(info);
        if (MySynthesizer.INFO.equals(info)) {
            return new MySynthesizer();
        }
        throw new IllegalArgumentException(
            "MidiDevice " + info + " not supported by this provider");
    }
}

// === MySynthesizer.java ===
package com.example.midi;

import java.util.*;
import javax.sound.midi.*;

public class MySynthesizer implements Synthesizer {

    static final MidiDevice.Info INFO = new Info();

    private boolean open = false;
    private final List<Receiver> receivers = new ArrayList<>();
    private final MidiChannel[] channels = new MidiChannel[16];

    private static class Info extends MidiDevice.Info {
        Info() {
            super("MySynthesizer", "Example Corp",
                  "Example Software Synthesizer", "1.0");
        }
    }

    @Override
    public MidiDevice.Info getDeviceInfo() {
        return INFO;
    }

    @Override
    public synchronized void open() throws MidiUnavailableException {
        if (!open) {
            // Initialize audio output, channels, etc.
            for (int i = 0; i < 16; i++) {
                channels[i] = new MyMidiChannel(i);
            }
            open = true;
        }
    }

    @Override
    public synchronized void close() {
        if (open) {
            for (Receiver r : new ArrayList<>(receivers)) {
                r.close();
            }
            receivers.clear();
            open = false;
        }
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public long getMicrosecondPosition() {
        return -1; // Not supported
    }

    @Override
    public int getMaxReceivers() {
        return -1; // Unlimited
    }

    @Override
    public int getMaxTransmitters() {
        return 0; // No transmitters
    }

    @Override
    public synchronized Receiver getReceiver() throws MidiUnavailableException {
        Receiver r = new MyReceiver();
        receivers.add(r);
        return r;
    }

    @Override
    public List<Receiver> getReceivers() {
        return Collections.unmodifiableList(new ArrayList<>(receivers));
    }

    @Override
    public Transmitter getTransmitter() throws MidiUnavailableException {
        throw new MidiUnavailableException("No transmitters available");
    }

    @Override
    public List<Transmitter> getTransmitters() {
        return Collections.emptyList();
    }

    // Synthesizer-specific methods
    @Override
    public int getMaxPolyphony() {
        return 64;
    }

    @Override
    public long getLatency() {
        return 50000; // 50ms
    }

    @Override
    public MidiChannel[] getChannels() {
        return channels.clone();
    }

    @Override
    public VoiceStatus[] getVoiceStatus() {
        return new VoiceStatus[0];
    }

    @Override
    public boolean isSoundbankSupported(Soundbank soundbank) {
        return soundbank instanceof MySoundbank;
    }

    @Override
    public Soundbank getDefaultSoundbank() {
        return null; // No default soundbank
    }

    @Override
    public Instrument[] getAvailableInstruments() {
        return new Instrument[0];
    }

    @Override
    public Instrument[] getLoadedInstruments() {
        return new Instrument[0];
    }

    @Override
    public boolean loadInstrument(Instrument instrument) {
        return false;
    }

    @Override
    public void unloadInstrument(Instrument instrument) {}

    @Override
    public boolean loadAllInstruments(Soundbank soundbank) {
        return false;
    }

    @Override
    public void unloadAllInstruments(Soundbank soundbank) {}

    @Override
    public boolean loadInstruments(Soundbank soundbank, Patch[] patchList) {
        return false;
    }

    @Override
    public void unloadInstruments(Soundbank soundbank, Patch[] patchList) {}

    @Override
    public boolean remapInstrument(Instrument from, Instrument to) {
        return false;
    }

    // Inner class for Receiver
    private class MyReceiver implements Receiver {
        private boolean closed = false;

        @Override
        public void send(MidiMessage message, long timeStamp) {
            if (closed) {
                throw new IllegalStateException("Receiver is closed");
            }
            // Process MIDI message
            int status = message.getStatus();
            if (status >= 0x80 && status < 0xF0) {
                int channel = status & 0x0F;
                int command = status & 0xF0;
                byte[] data = message.getMessage();
                // Route to appropriate channel...
            }
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                synchronized (MySynthesizer.this) {
                    receivers.remove(this);
                }
            }
        }
    }
}
```

### Project Structure

```
my-midi-provider/
  |-- src/
  |   +-- main/
  |       +-- java/
  |       |   +-- com/example/midi/
  |       |   |   +-- MySynthesizerProvider.java
  |       |   |   +-- MySynthesizer.java
  |       |   |   +-- MyMidiChannel.java
  |       |   |   +-- MySoundbankReader.java
  |       |   |   +-- MySoundbank.java
  |       |   +-- module-info.java
  |       +-- resources/
  |           +-- META-INF/services/
  |               +-- javax.sound.midi.spi.MidiDeviceProvider
  |               +-- javax.sound.midi.spi.SoundbankReader
  |-- pom.xml
```

### module-info.java

```java
module com.example.midi {
    requires java.desktop;

    exports com.example.midi;

    provides javax.sound.midi.spi.MidiDeviceProvider
        with com.example.midi.MySynthesizerProvider;

    provides javax.sound.midi.spi.SoundbankReader
        with com.example.midi.MySoundbankReader;
}
```

---

## Summary

To implement a MIDI SPI provider:

1. **Choose the appropriate SPI class(es)** to extend:
   - `MidiDeviceProvider` for MIDI devices
   - `MidiFileReader` for reading MIDI files
   - `MidiFileWriter` for writing MIDI files
   - `SoundbankReader` for reading soundbank files

2. **Implement all abstract methods** with proper null checking and exception handling

3. **Register your provider** via:
   - `module-info.java` (Java 9+)
   - `META-INF/services/` files (classpath)

4. **Follow the patterns** established by the JDK implementations:
   - Use static `Info` objects for single-device providers
   - Cache device instances for hardware providers
   - Handle stream marking/resetting in file readers
   - Return `null` from `SoundbankReader` for unrecognized formats

5. **Test thoroughly** with:
   - `MidiSystem.getMidiDeviceInfo()`
   - `MidiSystem.getMidiDevice()`
   - `MidiSystem.getSequence()`
   - `MidiSystem.getSoundbank()`

---

## References

- JDK Source: `src/java.desktop/share/classes/javax/sound/midi/`
- JDK Source: `src/java.desktop/share/classes/javax/sound/midi/spi/`
- JDK Implementations: `src/java.desktop/share/classes/com/sun/media/sound/`
- Java SE Documentation: [Java Sound Programmer's Guide](https://docs.oracle.com/javase/tutorial/sound/)
