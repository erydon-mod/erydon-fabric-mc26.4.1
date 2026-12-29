# Minecraft 1.21.1 integration references

Gradle excludes this directory from the 26.4.1 build and test runs. These sources preserve integration paths and probes that target older renderer APIs.

* Sodium 0.9 uses a new GPU arena and a MemorySegment staging buffer. The previous OpenGL arena fix, allocation probes and pending-rebuild hook depend on Sodium 0.6 internals.
* The previous experimental ordinary-terrain draw route and its probes relied on direct OpenGL access. Minecraft 26.4.1 manages rendering through the GPU backend. The current tests still exercise the CPU classifier, draw ranges, index order and shader sources.
* Iris 1.12 records block context per vertex and packs normals and tangents into 24 and 8 bits. The old inlay transport and column lighting hooks cannot safely write that format. The active tests check the current codec and ensure that incompatible 1.21.1 hooks stay disabled.
* Older Lithium, Starlight and WorldEdit mixins use private fields and methods that changed. These hooks are inactive on 26.4.1. The vanilla lighting and save paths remain in use.
* EMI integration needs a compatible 26.4.1 API.

The 1.21.1 branch retains the original buildable code. Run its version-specific probes there.
