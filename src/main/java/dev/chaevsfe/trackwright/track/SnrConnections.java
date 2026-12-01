package dev.chaevsfe.trackwright.track;

import com.zurrtum.create.content.trains.track.BezierConnection;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Objects;

public final class SnrConnections {
    private static final String CASING_GET = "railways$getTrackCasing";
    private static final String CASING_SET = "railways$setTrackCasing";
    private static final String ALTERNATE_GET = "railways$isAlternate";
    private static final String ALTERNATE_SET = "railways$setAlternate";

    private SnrConnections() {
    }

    public static void copy(BezierConnection from, BezierConnection to) {
        Method casingGet = method(from, CASING_GET, 0);
        Method casingSet = method(to, CASING_SET, 1);
        Method alternateGet = method(from, ALTERNATE_GET, 0);
        Method alternateSet = method(to, ALTERNATE_SET, 1);
        if (casingGet == null || casingSet == null || alternateGet == null || alternateSet == null) {
            return;
        }
        try {
            casingSet.invoke(to, casingGet.invoke(from));
            alternateSet.invoke(to, alternateGet.invoke(from));
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
        }
    }

    public static @Nullable Block casing(BezierConnection connection) {
        Method get = method(connection, CASING_GET, 0);
        if (get == null) {
            return null;
        }
        try {
            return get.invoke(connection) instanceof Block block ? block : null;
        } catch (ReflectiveOperationException | IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean sameExtras(BezierConnection first, BezierConnection second) {
        Method firstCasing = method(first, CASING_GET, 0);
        Method secondCasing = method(second, CASING_GET, 0);
        Method firstAlternate = method(first, ALTERNATE_GET, 0);
        Method secondAlternate = method(second, ALTERNATE_GET, 0);
        if (firstCasing == null || secondCasing == null || firstAlternate == null || secondAlternate == null) {
            return true;
        }
        try {
            return Objects.equals(firstCasing.invoke(first), secondCasing.invoke(second))
                && Objects.equals(firstAlternate.invoke(first), secondAlternate.invoke(second));
        } catch (ReflectiveOperationException | IllegalArgumentException e) {
            return true;
        }
    }

    private static @Nullable Method method(Object target, String name, int parameters) {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == parameters) {
                return method;
            }
        }
        return null;
    }
}
