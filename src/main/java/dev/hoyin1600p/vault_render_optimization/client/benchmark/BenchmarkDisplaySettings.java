package dev.hoyin1600p.vault_render_optimization.client.benchmark;

/** Captures both the saved option and live window limit; neither operation saves options. */
final class BenchmarkDisplaySettings implements AutoCloseable {
    interface Options {
        boolean vsync();
        int optionLimit();
        int windowLimit();
        void apply(boolean vsync, int optionLimit, int windowLimit);
    }

    private final Options options;
    private boolean vsync;
    private int optionLimit;
    private int windowLimit;
    private boolean suspended;
    private boolean closed;

    BenchmarkDisplaySettings(Options options) {
        this.options = options;
        vsync = options.vsync();
        optionLimit = options.optionLimit();
        windowLimit = options.windowLimit();
        try {
            options.apply(false, 260, 260);
        } catch (RuntimeException | Error failure) {
            try {
                options.apply(vsync, optionLimit, windowLimit);
            } catch (RuntimeException | Error restoreFailure) {
                failure.addSuppressed(restoreFailure);
            }
            throw failure;
        }
    }

    /** Restores player options while paused so opening Options never saves benchmark overrides. */
    void suspend() {
        if (!closed && !suspended) {
            suspended = true;
            options.apply(vsync, optionLimit, windowLimit);
        }
    }

    /** Re-captures current options (preserving player edits made while paused) and reapplies overrides. */
    void resume() {
        if (!closed && suspended) {
            vsync = options.vsync();
            optionLimit = options.optionLimit();
            windowLimit = options.windowLimit();
            suspended = false;
            try {
                options.apply(false, 260, 260);
            } catch (RuntimeException | Error failure) {
                suspended = true;
                try {
                    options.apply(vsync, optionLimit, windowLimit);
                } catch (RuntimeException | Error restoreFailure) {
                    failure.addSuppressed(restoreFailure);
                }
                throw failure;
            }
        }
    }

    public void close() {
        if (!closed) {
            closed = true;
            if (!suspended) {
                options.apply(vsync, optionLimit, windowLimit);
            }
        }
    }
}
