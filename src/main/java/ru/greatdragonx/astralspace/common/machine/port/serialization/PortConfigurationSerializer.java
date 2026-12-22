package ru.greatdragonx.astralspace.common.machine.port.serialization;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.port.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Сериализатор конфигурации ресурсных портов.
 *
 * <p>Сохраняет и восстанавливает текущие режимы
 * ресурсных портов в версионированном формате NBT.</p>
 *
 * <p>Не определяет ключ секции конкретного
 * ресурсного контура, не сериализует содержимое
 * хранилищ и не управляет жизненным циклом
 * механизма.</p>
 *
 * @see PortConfiguration
 * @see PortRules
 * @see PortPolicy
 */
public final class PortConfigurationSerializer {
    private static final int FORMAT_VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String MODES_KEY = "modes";

    private PortConfigurationSerializer() {}

    /**
     * Сохраняет текущую конфигурацию ресурсных
     * портов в указанной секции.
     *
     * <p>Записывает версию формата и отображение
     * стабильных идентификаторов портов
     * на точные имена их текущих режимов.</p>
     *
     * <p>Пустая конфигурация сохраняется
     * с версией формата и пустой картой режимов.</p>
     *
     * <p>Не проверяет доступность портов
     * и не вызывает callbacks конфигурации.</p>
     *
     * @param output        контекст сохранения состояния
     * @param key           ключ секции конфигурации
     * @param configuration конфигурация ресурсных портов
     * @param <I>           тип идентификаторов портов
     * @param <M>           тип режимов портов
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     */
    public static <I extends PortId<M>, M extends Enum<M> & PortMode> void save(
        @NonNull ValueOutput output,
        @NonNull String key,
        @NonNull PortConfiguration<I, M> configuration
    )
    {
        Objects.requireNonNull(output, "output cannot be null");
        Objects.requireNonNull(key, "key cannot be null");
        Objects.requireNonNull(configuration, "configuration cannot be null");

        ValueOutput section = output.child(key);
        section.putInt(VERSION_KEY, FORMAT_VERSION);

        ValueOutput modesOutput = section.child(MODES_KEY);
        Map<I, M> currentModes = configuration.snapshot();

        for (Map.Entry<I, M> entry : currentModes.entrySet()) {
            modesOutput.putString(entry.getKey().value(), entry.getValue().name());
        }
    }

    /**
     * Восстанавливает конфигурацию ресурсных портов
     * из указанной секции.
     *
     * <p>Восстановление начинается с полной карты
     * режимов по умолчанию независимо от ранее
     * установленных значений.</p>
     *
     * <p>Повреждённые данные и запрещённые режимы
     * заменяются режимом отказа, определённым
     * конфигурацией. Неизвестные идентификаторы
     * портов игнорируются.</p>
     *
     * <p>Неподдерживаемая версия формата отклоняется
     * до изменения конфигурации.</p>
     *
     * <p>Применяет восстановленные режимы однократно
     * без вызова callbacks конфигурации.</p>
     *
     * @param input         контекст восстановления состояния
     * @param key           ключ секции конфигурации
     * @param rules         правила ресурсных портов
     * @param configuration конфигурация ресурсных портов
     * @param policy        политика ресурсных портов
     * @param <I>           тип идентификаторов портов
     * @param <M>           тип режимов портов
     * @throws NullPointerException  если любой аргумент
     *                               равен {@code null}
     * @throws IllegalStateException если версия формата
     *                               не поддерживается
     */
    public static <I extends PortId<M>, M extends Enum<M> & PortMode> void load(
        @NonNull ValueInput input,
        @NonNull String key,
        @NonNull PortRules<I, M> rules,
        @NonNull PortConfiguration<I, M> configuration,
        @NonNull PortPolicy<I, M> policy
    )
    {
        Objects.requireNonNull(input, "input cannot be null");
        Objects.requireNonNull(key, "key cannot be null");
        Objects.requireNonNull(rules, "rules cannot be null");
        Objects.requireNonNull(configuration, "configuration cannot be null");
        Objects.requireNonNull(policy, "policy cannot be null");

        Map<I, M> restoredModes = new HashMap<>(rules.defaultModes());

        M disabledMode = configuration.getDisabledMode();
        Class<M> modeClass = disabledMode.getDeclaringClass();

        Optional<Tag> sectionOptional = input.read(key, ExtraCodecs.NBT);

        if (sectionOptional.isPresent()) {
            Optional<CompoundTag> modesOptional = readModesSection(sectionOptional.get(), key);

            if (modesOptional.isEmpty()) {
                restoredModes.replaceAll((portId, mode) -> disabledMode);
            } else {
                CompoundTag modes = modesOptional.get();

                for (Map.Entry<I, M> entry : restoredModes.entrySet()) {
                    I portId = entry.getKey();
                    Tag modeTag = modes.get(portId.value());

                    if (modeTag == null) {
                        continue;
                    }

                    if (!(modeTag instanceof StringTag(String value))) {
                        entry.setValue(disabledMode);
                        continue;
                    }

                    M mode;

                    try {
                        mode = Enum.valueOf(modeClass, value);
                    } catch (IllegalArgumentException exception) {
                        mode = disabledMode;
                    }

                    if (!policy.canChangeMode(portId, mode)) {
                        mode = disabledMode;
                    }

                    entry.setValue(mode);
                }
            }
        }

        configuration.restoreModes(restoredModes, policy);
    }

    /**
     * Читает вложенную секцию режимов ресурсных портов.
     *
     * <p>Проверяет тип корневой секции, наличие
     * и точный NBT-тип версии формата, а также
     * тип вложенной секции режимов.</p>
     *
     * <p>Отсутствующие или повреждённые метаданные
     * представляются пустым Optional.
     * Неподдерживаемая версия формата отклоняется
     * с исключением.</p>
     *
     * @param sectionTag исходный NBT-тег секции
     * @param key        ключ секции конфигурации
     * @return вложенная секция режимов либо
     * пустой Optional при повреждённых данных
     * @throws IllegalStateException если версия
     *                               не поддерживается
     */
    private static @NonNull Optional<CompoundTag> readModesSection(
        @NonNull Tag sectionTag,
        @NonNull String key
    )
    {
        if (!(sectionTag instanceof CompoundTag section)) {
            return Optional.empty();
        }

        if (!(section.get(VERSION_KEY) instanceof IntTag versionTag)) {
            return Optional.empty();
        }

        int version = versionTag.intValue();

        if (version != FORMAT_VERSION) {
            throw new IllegalStateException("Unsupported port configuration version for section '" +
                key +
                "': expected " +
                FORMAT_VERSION +
                ", got " +
                version);
        }

        if (!(section.get(MODES_KEY) instanceof CompoundTag modes)) {
            return Optional.empty();
        }

        return Optional.of(modes);
    }
}
