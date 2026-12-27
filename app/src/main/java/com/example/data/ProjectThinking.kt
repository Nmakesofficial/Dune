package com.example.data

/** Thinking layers the model goes through, inside a single request, before answering with a project. */
object ProjectThinking {
    const val LAYERS = " THINKING LAYERS (apply to any language and stack; go through them in order, silently, before writing):" +
        " L1 Intent: real goal, users, platform, constraints, unstated needs." +
        " L2 Scope: features required for a complete working product." +
        " L3 Architecture: layers, modules, data model, state, data flow." +
        " L4 Contracts: every file, its responsibility and the signatures shared between files." +
        " L5 Failure cases: errors, empty states, security, permissions, performance." +
        " L6 Implementation: every file in full, including build config, entry point, manifest, dependencies and README; no TODOs or stubs." +
        " L7 Review: trace imports, names, versions and the build and run path; fix problems before answering."
}
