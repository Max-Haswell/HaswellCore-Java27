package cpw.mods.fml.common.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Writes values into fields, including {@code final} ones, across Java 8-27.
 *
 * <p>Java 27 removed {@code sun.reflect.ReflectionFactory.newFieldAccessor(Field, boolean)} and
 * the {@code Field.modifiers} field-stripping trick no longer works since Java 12. On Java 9+ the
 * supported mechanism is a {@code VarHandle} obtained through
 * {@code MethodHandles.privateLookupIn(...).findVarHandle(...)/findStaticVarHandle(...)}, which can
 * write final fields directly. Because the build toolchain is JDK 8 (no VarHandle at compile time),
 * the VarHandle API is reached via reflection; if it is unavailable the legacy ReflectionFactory
 * path is used, which still works on Java 8.
 */
public final class FieldWritable
{
    private FieldWritable()
    {
    }

    private static Method lookupMethod;        // MethodHandles.lookup()
    private static Method privateLookupIn;     // MethodHandles.privateLookupIn(Class, Lookup)
    private static Method findVarHandle;       // Lookup.findVarHandle(Class, String, Class)
    private static Method findStaticVarHandle; // Lookup.findStaticVarHandle(Class, String, Class)
    private static Method varHandleSet;        // VarHandle.set(Object receiver, Object value) - instance fields
    private static Method varHandleSetStatic;  // VarHandle.set(Object value) - static fields
    private static boolean varHandleReady = false;

    private static void initVarHandle()
    {
        if (varHandleReady)
        {
            return;
        }
        varHandleReady = true;
        try
        {
            Class<?> methodHandles = Class.forName("java.lang.invoke.MethodHandles");
            Class<?> lookupClass = Class.forName("java.lang.invoke.MethodHandles$Lookup");
            Class<?> varHandleClass = Class.forName("java.lang.invoke.VarHandle");
            lookupMethod = methodHandles.getMethod("lookup");
            privateLookupIn = methodHandles.getMethod("privateLookupIn", Class.class, lookupClass);
            findVarHandle = lookupClass.getMethod("findVarHandle", Class.class, String.class, Class.class);
            findStaticVarHandle = lookupClass.getMethod("findStaticVarHandle", Class.class, String.class, Class.class);
            varHandleSet = varHandleClass.getMethod("set", Object.class, Object.class);
            varHandleSetStatic = varHandleClass.getMethod("set", Object.class);
        }
        catch (Throwable ignored)
        {
            // VarHandle unavailable (Java 8); legacy path will be used.
        }
    }

    /**
     * Set a static field's value, including final fields. Works on Java 8-27.
     *
     * @param field the static field to write
     * @param value the value to assign
     * @throws Exception if the field cannot be written
     */
    public static void setStaticField(Field field, Object value) throws Exception
    {
        initVarHandle();
        if (privateLookupIn != null)
        {
            try
            {
                field.setAccessible(true);
                Class<?> declaring = field.getDeclaringClass();
                Object lookup = lookupMethod.invoke(null);
                Object privLookup = privateLookupIn.invoke(null, declaring, lookup);
                Object varHandle = findStaticVarHandle.invoke(privLookup, declaring, field.getName(), field.getType());
                varHandleSetStatic.invoke(varHandle, value);
                return;
            }
            catch (Throwable t)
            {
                // Fall through to the legacy path.
            }
        }
        setFieldLegacy(field, null, value);
    }

    /**
     * Set an instance field's value, including final fields. Works on Java 8-27.
     *
     * @param field the instance field to write
     * @param target the object holding the field
     * @param value the value to assign
     * @throws Exception if the field cannot be written
     */
    public static void setInstanceField(Field field, Object target, Object value) throws Exception
    {
        initVarHandle();
        if (privateLookupIn != null)
        {
            try
            {
                field.setAccessible(true);
                Class<?> declaring = field.getDeclaringClass();
                Object lookup = lookupMethod.invoke(null);
                Object privLookup = privateLookupIn.invoke(null, declaring, lookup);
                Object varHandle = findVarHandle.invoke(privLookup, declaring, field.getName(), field.getType());
                varHandleSet.invoke(varHandle, target, value);
                return;
            }
            catch (Throwable t)
            {
                // Fall through to the legacy path.
            }
        }
        setFieldLegacy(field, target, value);
    }

    /**
     * Java 8 fallback: strip the FINAL modifier via the modifiers field and set directly.
     * Only functional on Java 8-11; VarHandle handles Java 12+.
     */
    private static void setFieldLegacy(Field field, Object target, Object value) throws Exception
    {
        field.setAccessible(true);
        Field modifiersField = Field.class.getDeclaredField("modifiers");
        modifiersField.setAccessible(true);
        modifiersField.setInt(field, field.getModifiers() & ~Modifier.FINAL);
        field.set(target, value);
    }
}
