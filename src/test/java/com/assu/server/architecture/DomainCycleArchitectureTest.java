package com.assu.server.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class DomainCycleArchitectureTest {

    private static final String BASELINE_PATH = "src/test/resources/architecture/domain-cycle-baseline.txt";
    private static final Path BASELINE = resolveBaseline();
    private static final Pattern MODULE =
            Pattern.compile("^com\\.assu\\.server\\.((?:domain|global|infra)\\.\\w+)\\..*");

    // 전체 빈을 조립하는 설정 패키지는 모든 모듈을 알아도 되므로(composition root) 순환 판단에서 뺀다
    private static final Set<String> COMPOSITION_ROOTS = Set.of("global.config");

    @Test
    void moduleCyclesShouldNotGrow() throws IOException {
        Set<String> cyclicEdges = findCyclicEdges(collectModuleEdges());

        if (Boolean.getBoolean("archunit.domainCycles.update")) {
            Files.write(BASELINE, cyclicEdges);
            return;
        }

        Set<String> baseline = new TreeSet<>(Files.readAllLines(BASELINE));
        Set<String> newCycles = new TreeSet<>(cyclicEdges);
        newCycles.removeAll(baseline);
        Set<String> resolvedCycles = new TreeSet<>(baseline);
        resolvedCycles.removeAll(cyclicEdges);

        assertThat(newCycles)
                .as("새로 생긴 모듈(domain·global·infra) 간 순환 의존입니다. 의존 방향을 바꾸거나 이벤트·ID 참조로 끊어 주세요")
                .isEmpty();
        assertThat(resolvedCycles)
                .as("순환이 해소된 의존입니다. %s에서 해당 줄을 지워 주세요", BASELINE)
                .isEmpty();
    }

    private Map<String, Set<String>> collectModuleEdges() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.assu.server");
        Map<String, Set<String>> edges = new TreeMap<>();
        for (JavaClass javaClass : classes) {
            Optional<String> source = moduleOf(javaClass.getName());
            if (source.isEmpty()) {
                continue;
            }
            for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                moduleOf(dependency.getTargetClass().getName())
                        .filter(target -> !target.equals(source.get()))
                        .ifPresent(target -> edges.computeIfAbsent(source.get(), key -> new TreeSet<>())
                                .add(target));
            }
        }
        return edges;
    }

    private Set<String> findCyclicEdges(Map<String, Set<String>> edges) {
        Set<String> cyclicEdges = new TreeSet<>();
        edges.forEach((source, targets) -> targets.stream()
                .filter(target -> reaches(edges, target, source))
                .forEach(target -> cyclicEdges.add(source + " -> " + target)));
        return cyclicEdges;
    }

    private boolean reaches(Map<String, Set<String>> edges, String from, String to) {
        Set<String> visited = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(List.of(from));
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (current.equals(to)) {
                return true;
            }
            if (visited.add(current)) {
                queue.addAll(edges.getOrDefault(current, Set.of()));
            }
        }
        return false;
    }

    private Optional<String> moduleOf(String className) {
        Matcher matcher = MODULE.matcher(className);
        return matcher.matches()
                ? Optional.of(matcher.group(1)).filter(module -> !COMPOSITION_ROOTS.contains(module))
                : Optional.empty();
    }

    // 작업 디렉터리와 무관하게 찾도록, 컴파일된 테스트 클래스 위치에서 프로젝트 루트(settings.gradle)를 거슬러 찾는다
    private static Path resolveBaseline() {
        try {
            Path location = Path.of(DomainCycleArchitectureTest.class
                    .getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI());
            for (Path dir = location; dir != null; dir = dir.getParent()) {
                if (Files.exists(dir.resolve("settings.gradle"))) {
                    return dir.resolve(BASELINE_PATH);
                }
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException("테스트 클래스 위치를 확인할 수 없습니다", e);
        }
        throw new IllegalStateException("프로젝트 루트(settings.gradle)를 찾을 수 없습니다");
    }
}
