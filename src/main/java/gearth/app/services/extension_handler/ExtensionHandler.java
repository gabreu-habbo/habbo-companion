/*
 * Replaces G-Earth's ExtensionHandler inside Habbo Companion.
 * G-Earth: Copyright (c) 2018 sirjonasxx, MIT License (see licenses/G-Earth-LICENSE.txt).
 *
 * G-Earth holds every game packet until each connected extension (a separate process, over a socket) hands it
 * back, so one slow or broken extension silently stops that packet. Habbo Companion has no extension processes:
 * its tools run in this process, look at the packet right here, and it goes on at once.
 */
package gearth.app.services.extension_handler;

import gearth.protocol.HMessage;

import java.io.IOException;
import java.util.function.Consumer;

public class ExtensionHandler {

    private final Consumer<HMessage> tools;
    private final Consumer<Throwable> errors;
    /** Tools were written for G-Earth, which hands them one packet at a time from both directions. */
    private final Object oneAtATime = new Object();

    public ExtensionHandler(Consumer<HMessage> tools, Consumer<Throwable> errors) {
        this.tools = tools;
        this.errors = errors;
    }

    public void handle(HMessage message, OnHMessageHandled done) {
        synchronized (oneAtATime) {
            try {
                tools.accept(message);
            } catch (RuntimeException e) {
                errors.accept(e);   // a tool's mistake must never hold the game up
            }
        }
        try {
            done.finished(message);
        } catch (IOException e) {
            errors.accept(e);
        }
    }
}
