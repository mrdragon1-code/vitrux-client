/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;

import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/**
 * The little of Discord's local IPC that Rich Presence needs: connect, hand over the application ID, set the activity.
 * Nothing runs in the background, the caller polls. A Discord that has closed only shows when something is written, so
 * the activity has to be sent again now and then.
 */
public final class DiscordIpc implements Closeable {
    private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;
    private static final int HEADER = 8;
    private static final int INVALID_APPLICATION = 4000;
    private static final int PIPES = 10;

    private final Pipe pipe;
    private final ByteBuffer input = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN);
    private boolean ready;

    private DiscordIpc(Pipe pipe) {
        this.pipe = pipe;
    }

    /** @return a connection to the Discord app running on this computer, or {@code null} if there is none */
    public static @Nullable DiscordIpc connect(long applicationId) {
        Pipe pipe = openPipe();
        return pipe == null ? null : greet(pipe, applicationId);
    }

    private static @Nullable DiscordIpc greet(Pipe pipe, long applicationId) {
        DiscordIpc discord = new DiscordIpc(pipe);
        JsonObject handshake = new JsonObject();
        handshake.addProperty("v", 1);
        handshake.addProperty("client_id", Long.toString(applicationId));

        try {
            discord.send(HANDSHAKE, handshake);
            return discord;
        } catch (IOException _) {
            discord.close();
            return null;
        }
    }

    /** Whether Discord has accepted the application, so that an activity can be set. */
    public boolean isReady() {
        return ready;
    }

    /**
     * Handles what Discord sent since the last call, without waiting for more.
     *
     * @return why Discord refuses the application or the activity, or {@code null}
     * @throws IOException if the connection is gone
     */
    public @Nullable String poll() throws IOException {
        pipe.readAvailable(input);
        input.flip();

        try {
            while (input.remaining() >= HEADER) {
                int start = input.position();
                int opcode = input.getInt(start);
                int length = input.getInt(start + 4);
                if (length < 0 || length > input.capacity() - HEADER) throw new IOException("Bad frame from Discord: " + length + " bytes");
                if (input.remaining() < HEADER + length) break;

                byte[] body = new byte[length];
                input.position(start + HEADER);
                input.get(body);

                String refusal = handle(opcode, parse(body));
                if (refusal != null) return refusal;
            }
        } finally {
            input.compact();
        }

        return null;
    }

    private static JsonObject parse(byte[] body) throws IOException {
        try {
            return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("Unreadable frame from Discord", e);
        }
    }

    private @Nullable String handle(int opcode, JsonObject data) throws IOException {
        switch (opcode) {
            case PING -> send(PONG, data);
            case CLOSE -> {
                if (data.has("code") && data.get("code").getAsInt() == INVALID_APPLICATION) return text(data, "message");
                throw new IOException("Discord closed the connection: " + text(data, "message"));
            }
            case FRAME -> {
                String event = text(data, "evt");
                if (event.equals("READY")) ready = true;
                else if (event.equals("ERROR") && data.get("data") instanceof JsonObject error) return text(error, "message");
            }
            default -> {
            }
        }

        return null;
    }

    private static String text(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    /** @param activity the activity object of Discord's {@code SET_ACTIVITY} command */
    public void setActivity(JsonObject activity) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        args.add("activity", activity);

        JsonObject command = new JsonObject();
        command.addProperty("cmd", "SET_ACTIVITY");
        command.add("args", args);
        command.addProperty("nonce", UUID.randomUUID().toString());
        send(FRAME, command);
    }

    private void send(int opcode, JsonObject data) throws IOException {
        byte[] body = data.toString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer frame = ByteBuffer.allocate(HEADER + body.length).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(opcode).putInt(body.length).put(body).flip();
        pipe.write(frame);
    }

    /** Discord removes the activity when the connection ends. */
    @Override
    public void close() {
        try {
            pipe.close();
        } catch (IOException _) {
            // Already gone
        }
    }

    private static @Nullable Pipe openPipe() {
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        String folder = windows ? null : socketFolder();

        for (int i = 0; i < PIPES; i++) {
            try {
                // Java 25 reads the \\?\ prefix as part of a file path and drops it, so the pipe has to be named with \\.\
                return windows ? new WindowsPipe("\\\\.\\pipe\\discord-ipc-" + i) : new UnixPipe(Path.of(folder, "discord-ipc-" + i));
            } catch (IOException _) {
                // Nothing listens here, try the next number
            }
        }

        return null;
    }

    private static String socketFolder() {
        for (String variable : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String folder = System.getenv(variable);
            if (folder != null) return folder;
        }

        return "/tmp";
    }

    private interface Pipe extends Closeable {
        /** Moves the bytes that have already arrived into the buffer. */
        void readAvailable(ByteBuffer buffer) throws IOException;

        void write(ByteBuffer frame) throws IOException;
    }

    private static final class WindowsPipe implements Pipe {
        private final RandomAccessFile file;

        private WindowsPipe(String name) throws IOException {
            file = new RandomAccessFile(name, "rw");
        }

        @Override
        public void readAvailable(ByteBuffer buffer) throws IOException {
            // The length of a pipe is what waits to be read
            int count = (int) Math.min(file.length(), buffer.remaining());
            if (count <= 0) return;

            file.readFully(buffer.array(), buffer.position(), count);
            buffer.position(buffer.position() + count);
        }

        @Override
        public void write(ByteBuffer frame) throws IOException {
            file.write(frame.array());
        }

        @Override
        public void close() throws IOException {
            file.close();
        }
    }

    private static final class UnixPipe implements Pipe {
        private final SocketChannel channel;

        private UnixPipe(Path path) throws IOException {
            channel = SocketChannel.open(StandardProtocolFamily.UNIX);

            try {
                channel.connect(UnixDomainSocketAddress.of(path));
                channel.configureBlocking(false);
            } catch (IOException e) {
                channel.close();
                throw e;
            }
        }

        @Override
        public void readAvailable(ByteBuffer buffer) throws IOException {
            if (channel.read(buffer) < 0) throw new IOException("Discord closed the connection");
        }

        @Override
        public void write(ByteBuffer frame) throws IOException {
            while (frame.hasRemaining()) {
                if (channel.write(frame) == 0) throw new IOException("Discord is not reading");
            }
        }

        @Override
        public void close() throws IOException {
            channel.close();
        }
    }
}
