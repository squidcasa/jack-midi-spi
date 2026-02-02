package casa.squid.jack.midi;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Transmitter;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tests for JACK MIDI SPI.
 * <p>
 * Note: These tests require a running JACK server.
 * Tests will be skipped (not fail) if JACK is unavailable.
 */
public class JackMidiDeviceProviderTest {

    /**
     * Test that the provider is registered and returns device info.
     */
    @Test
    public void testProviderRegistered() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        // If JACK isn't running, we get empty array
        // Check for initialization error
        Throwable error = JackMidiDeviceProvider.getInitializationError();
        if (error != null) {
            System.out.println("JACK not available: " + error.getMessage());
            return; // Skip test
        }
        
        // Should have at least 2 devices (1 in, 1 out)
        assertTrue("Should have at least 2 devices", infos.length >= 2);
        
        for (MidiDevice.Info info : infos) {
            System.out.println("Found device: " + info.getName() 
                + " - " + info.getDescription());
        }
    }

    /**
     * Test getting devices through MidiSystem (SPI integration).
     */
    @Test
    public void testMidiSystemIntegration() {
        MidiDevice.Info[] allDevices = MidiSystem.getMidiDeviceInfo();
        
        boolean foundJackDevice = false;
        for (MidiDevice.Info info : allDevices) {
            if (info.getVendor().contains("JACK")) {
                foundJackDevice = true;
                System.out.println("Found JACK device via MidiSystem: " 
                    + info.getName());
            }
        }
        
        // If JACK is running, we should find devices
        // If not, this test just passes without finding any
        System.out.println("Total MIDI devices: " + allDevices.length 
            + ", found JACK: " + foundJackDevice);
    }

    /**
     * Test that input device provides transmitters.
     */
    @Test
    public void testInputDeviceTransmitter() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        if (JackMidiDeviceProvider.getInitializationError() != null) {
            System.out.println("Skipping - JACK not available");
            return;
        }
        
        // Find an input device
        for (MidiDevice.Info info : infos) {
            try {
                MidiDevice device = provider.getDevice(info);
                if (device.getMaxTransmitters() != 0) {
                    // This is an input device
                    device.open();
                    try {
                        Transmitter transmitter = device.getTransmitter();
                        assertNotNull("Should get transmitter", transmitter);
                        
                        // Verify we can set a receiver
                        transmitter.setReceiver(new Receiver() {
                            @Override
                            public void send(javax.sound.midi.MidiMessage msg, long ts) {
                                System.out.println("Received: " + msg);
                            }
                            @Override
                            public void close() {}
                        });
                        
                        transmitter.close();
                    } finally {
                        device.close();
                    }
                    return; // Test passed
                }
            } catch (MidiUnavailableException e) {
                // Try next device
            }
        }
    }

    /**
     * Test that output device provides receivers.
     */
    @Test
    public void testOutputDeviceReceiver() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        if (JackMidiDeviceProvider.getInitializationError() != null) {
            System.out.println("Skipping - JACK not available");
            return;
        }
        
        // Find an output device
        for (MidiDevice.Info info : infos) {
            try {
                MidiDevice device = provider.getDevice(info);
                if (device.getMaxReceivers() != 0) {
                    // This is an output device
                    device.open();
                    try {
                        Receiver receiver = device.getReceiver();
                        assertNotNull("Should get receiver", receiver);
                        
                        // Send a test message
                        ShortMessage msg = new ShortMessage();
                        msg.setMessage(ShortMessage.NOTE_ON, 0, 60, 100);
                        receiver.send(msg, -1);
                        
                        receiver.close();
                    } finally {
                        device.close();
                    }
                    return; // Test passed
                }
            } catch (Exception e) {
                // Try next device
            }
        }
    }

    /**
     * Test that input device rejects receiver requests.
     */
    @Test
    public void testInputDeviceNoReceiver() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        if (JackMidiDeviceProvider.getInitializationError() != null) {
            System.out.println("Skipping - JACK not available");
            return;
        }
        
        // Find an input device
        for (MidiDevice.Info info : infos) {
            try {
                MidiDevice device = provider.getDevice(info);
                if (device.getMaxReceivers() == 0) {
                    // This is an input device
                    device.open();
                    try {
                        device.getReceiver();
                        fail("Should throw MidiUnavailableException");
                    } catch (MidiUnavailableException expected) {
                        // Good
                    } finally {
                        device.close();
                    }
                    return;
                }
            } catch (MidiUnavailableException e) {
                // Try next
            }
        }
    }

    /**
     * Test that output device rejects transmitter requests.
     */
    @Test
    public void testOutputDeviceNoTransmitter() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        if (JackMidiDeviceProvider.getInitializationError() != null) {
            System.out.println("Skipping - JACK not available");
            return;
        }
        
        // Find an output device
        for (MidiDevice.Info info : infos) {
            try {
                MidiDevice device = provider.getDevice(info);
                if (device.getMaxTransmitters() == 0) {
                    // This is an output device
                    device.open();
                    try {
                        device.getTransmitter();
                        fail("Should throw MidiUnavailableException");
                    } catch (MidiUnavailableException expected) {
                        // Good
                    } finally {
                        device.close();
                    }
                    return;
                }
            } catch (MidiUnavailableException e) {
                // Try next
            }
        }
    }

    /**
     * Test device info values.
     */
    @Test  
    public void testDeviceInfo() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        MidiDevice.Info[] infos = provider.getDeviceInfo();
        
        if (JackMidiDeviceProvider.getInitializationError() != null) {
            System.out.println("Skipping - JACK not available");
            return;
        }
        
        for (MidiDevice.Info info : infos) {
            assertNotNull("Name should not be null", info.getName());
            assertNotNull("Vendor should not be null", info.getVendor());
            assertNotNull("Description should not be null", info.getDescription());
            assertNotNull("Version should not be null", info.getVersion());
            
            assertEquals("Vendor should be JACK", 
                "JACK Audio Connection Kit", info.getVendor());
            assertTrue("Name should contain client name", 
                info.getName().contains(":"));
        }
    }

    /**
     * Test illegal argument for unknown device info.
     */
    @Test(expected = IllegalArgumentException.class)
    public void testUnknownDeviceInfo() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        
        // Create a fake info that's not from this provider
        MidiDevice.Info fakeInfo = new MidiDevice.Info(
            "Fake", "Fake", "Fake", "1.0") {};
        
        provider.getDevice(fakeInfo);
    }

    /**
     * Test null device info.
     */
    @Test(expected = NullPointerException.class)
    public void testNullDeviceInfo() {
        JackMidiDeviceProvider provider = new JackMidiDeviceProvider();
        provider.getDevice(null);
    }
}
