Implement a SPI (Service Provider Interface) for javax.sound.midi, backed by
JNA-Jack.

We are only going to handle input/output devices, no loading/saving of midi
files, no sequencer, no synths, no soundfonts.

The SPI should open a number of jack midi input/output ports (default = 1 each,
but can be set through system property), and these should then show up as
javax.sound.midi devices. Make the name of the jack client "Java" but
configurable through system properties, name the ports "in 1", "in 2", "out 1",
etc.

Don't attempt to connect these through jack, just provide the ports, and allow
the user to send or receive midi events.

Include a pom.xml, `mvn install` should work.

Check the markdown files under context/ for all details about the APIs you will
be using.

As a package prefix, and maven group id, use `casa.squid`.
