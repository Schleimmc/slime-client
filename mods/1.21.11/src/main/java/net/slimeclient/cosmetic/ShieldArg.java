package net.slimeclient.cosmetic;

import java.util.Iterator;
import java.util.Set;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The shield's render argument with the Slime shield texture attached. Shields are drawn later from
 * their render state, so the texture has to travel with the item's components.
 */
public record ShieldArg(DataComponentMap components, Identifier texture) implements DataComponentMap {
    @Override
    public <T> @Nullable T get(DataComponentType<? extends T> type) {
        return components.get(type);
    }

    @Override
    public Set<DataComponentType<?>> keySet() {
        return components.keySet();
    }

    @Override
    public Iterator<TypedDataComponent<?>> iterator() {
        return components.iterator();
    }
}
