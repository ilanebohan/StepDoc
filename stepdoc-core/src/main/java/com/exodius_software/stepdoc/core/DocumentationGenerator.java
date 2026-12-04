package com.exodius_software.stepdoc.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.exodius_software.stepdoc.core.model.StepCatalog;
import com.exodius_software.stepdoc.core.parser.StepDefinitionParser;
import com.exodius_software.stepdoc.core.render.OutputFormat;
import com.exodius_software.stepdoc.core.render.RenderOptions;
import com.exodius_software.stepdoc.core.usage.StepUsage;
import com.exodius_software.stepdoc.core.usage.StepUsageAnalyzer;

/**
 * Entry point for build tools: scan sources, read the feature files when usage is shown,
 * write one file per requested format.
 */
public final class DocumentationGenerator {

    /**
     * Where and how the documentation is written.
     *
     * @param directory created if missing
     * @param baseName  file name without extension, each format adds its own
     * @param formats   at least one
     */
    public record OutputSettings(Path directory, String baseName, Set<OutputFormat> formats) {

        public OutputSettings {
            Objects.requireNonNull(directory, "directory");
            Objects.requireNonNull(baseName, "baseName");
            if (baseName.isBlank()) {
                throw new IllegalArgumentException("Output file name must not be blank");
            }
            if (formats.isEmpty()) {
                throw new IllegalArgumentException("At least one output format is required");
            }
            formats = Set.copyOf(formats);
        }
    }

    /**
     * What was generated, so the caller can report it.
     *
     * @param usage {@link StepUsage#NOT_REQUESTED} when usage is not shown; otherwise its
     *              {@code notAnalyzedReason} tells why the documents say nothing about usage
     */
    public record Result(StepCatalog catalog, StepUsage usage, List<Path> writtenFiles) {

        public Result {
            writtenFiles = List.copyOf(writtenFiles);
        }
    }

    private final StepDefinitionParser parser = new StepDefinitionParser();

    /**
     * @param featureDirectories searched for {@code .feature} files, only read when
     *                           {@link RenderOptions#showUsage()} is set
     */
    public Result generate(SourceSettings sources, List<Path> featureDirectories, OutputSettings output,
                           RenderOptions options) throws IOException {
        StepCatalog catalog = parser.parseDirectories(sources.roots(), sources.encoding());
        StepUsage usage = usageOf(catalog, featureDirectories, options);
        Files.createDirectories(output.directory());
        List<Path> writtenFiles = new ArrayList<>();
        for (OutputFormat format : EnumSet.copyOf(output.formats())) { // enum order: stable output listing
            Path file = output.directory().resolve(output.baseName() + "." + format.fileExtension());
            Files.writeString(file, format.renderer().render(catalog, usage, options));
            writtenFiles.add(file);
        }
        return new Result(catalog, usage, writtenFiles);
    }

    /** Where the feature files use each step, or {@link StepUsage#NOT_REQUESTED} when usage is not shown. */
    static StepUsage usageOf(StepCatalog catalog, List<Path> featureDirectories, RenderOptions options)
            throws IOException {
        return options.showUsage() ? StepUsageAnalyzer.analyze(catalog, featureDirectories) : StepUsage.NOT_REQUESTED;
    }
}
