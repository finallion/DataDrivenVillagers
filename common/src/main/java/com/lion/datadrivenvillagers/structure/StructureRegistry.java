package com.lion.datadrivenvillagers.structure;

import com.lion.datadrivenvillagers.CopyOnWrite;
import com.lion.datadrivenvillagers.LoadError;
import com.lion.datadrivenvillagers.LoadErrors;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/// Loaded structure definitions. Read by the template mixin on every lookup of an id in our namespace,
/// so it must answer without disk access; that lookup runs on world generation's worker threads while
/// `/ddv reload` rewrites the registry on the server thread, hence snapshots swapped whole, see
/// {@link CopyOnWrite}.
public final class StructureRegistry {

    private static volatile Map<Identifier, StructureDefinition> definitions = Collections.emptyMap();
    private static final LoadErrors errors = new LoadErrors();

    private StructureRegistry() {
    }

    public static void add(StructureDefinition definition) {
        definitions = CopyOnWrite.with(definitions, definition.id(), definition);
    }

    public static void remove(Identifier id) {
        definitions = CopyOnWrite.without(definitions, id);
    }

    public static Optional<StructureDefinition> get(Identifier id) {
        return Optional.ofNullable(definitions.get(id));
    }

    /// Empty for an author's nbt, served under the definition id itself rather than `id/village`.
    public static Optional<GeneratedTemplate> generated(Identifier templateId) {
        String path = templateId.getPath();
        int slash = path.lastIndexOf('/');
        if (slash < 0) {
            return Optional.empty();
        }
        Identifier base = Identifier.fromNamespaceAndPath(templateId.getNamespace(), path.substring(0, slash));
        StructureDefinition definition = definitions.get(base);
        if (definition == null || !definition.generated()) {
            return Optional.empty();
        }
        return Optional.of(new GeneratedTemplate(definition, path.substring(slash + 1)));
    }

    public record GeneratedTemplate(StructureDefinition definition, String village) {
    }

    public static List<StructureDefinition> ordered() {
        return List.copyOf(definitions.values());
    }

    public static void addError(String file, String reason) {
        errors.add(file, reason);
    }

    public static void clearErrors() {
        errors.clear();
    }

    public static List<LoadError> errors() {
        return errors.list();
    }

    public static boolean isEmpty() {
        return definitions.isEmpty();
    }
}
