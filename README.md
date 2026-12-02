Usually, when extracting fluids from Modern Industrialization machines using Create pipes a pump is required. This small addon mod automatically applies pressure to standard pipes, simulating a Create pump, if the machine has "auto-eject fluid" enabled.

The code works like this: 
After the initial check to see if there’s a handler who can keep fluids nearby, executes = `VirtualPump.tryPressurize(...);` which identifies connected pipes and terminal points applying pressure throughout a virtual pump.
