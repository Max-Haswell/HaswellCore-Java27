package cpw.mods.fml.common.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Writes values into fields, including {@code final} ones, across Java 8-27.
 *
 * <p>Java 27 removed {@code sun.reflect.ReflectionFactory.newFieldAccessor(Field, boolean)} and
 * the {@code Field.modifiers} field-stripping trick no longer works since Java 12, so that legacy
 * path is only used when the VarHandle API is entirely unavailable (Java 8). On Java 9+ the writes
 * go through a {@code VarHandle} obtained via
 * {@code MethodHandles.privateLookupIn(...).findVarHandle(...)/findStaticVarHandle(...)}, which can
 * write final fields directly. If the VarHandle path is unavailable or fails for any reason, a
 * {@code sun.misc.Unsafe} fallback (staticFieldBase/putObjectVolatile) still performs the write on
 * Java 9-27; Unsafe is deprecated but functional, and it is only used when the supported VarHandle
 * mechanism cannot do the job. Only if both VarHandle and Unsafe are unavailable (Java 8) does the
 * code fall back to stripping the FINAL modifier via the {@code Field.modifiers} field. Because the
 * build toolchain is JDK 8 (no VarHandle at compile time), both the VarHandle and Unsafe APIs are
 * reached via reflection.</p>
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
    private static Method findVirtual;         // Lookup.findVirtual(Class, String, MethodType)
    private static Method methodTypeMethod;    // MethodType.methodType(Class, Class...)
    private static Method methodHandleInvoke;  // MethodHandle.invokeWithArguments(Object...)
    private static Object varHandleSetHandle;  // polymorphic MethodHandle for VarHandle.set (cached)
    private static boolean varHandleReady = false;
    private static Throwable varHandleInitFailure;   // reason VarHandle init failed (diagnostics)

    private static Object unsafeInstance;   // sun.misc.Unsafe instance
    private static Method unsafeStaticFieldOffset;  // Unsafe.staticFieldOffset(Field)
    private static Method unsafeStaticFieldBase;    // Unsafe.staticFieldBase(Field)
    private static Method unsafeObjectFieldOffset;   // Unsafe.objectFieldOffset(Field)
    private static Method unsafePutObjectVolatile;   // Unsafe.putObjectVolatile(Object, long, Object)
    private static Method unsafeAllocateInstance;      // Unsafe.allocateInstance(Class)
    private static Method unsafePutBooleanVolatile;   // Unsafe.putBooleanVolatile(Object, long, boolean)
    private static Method unsafePutByteVolatile;      // Unsafe.putByteVolatile(Object, long, byte)
    private static Method unsafePutShortVolatile;     // Unsafe.putShortVolatile(Object, long, short)
    private static Method unsafePutIntVolatile;       // Unsafe.putIntVolatile(Object, long, int)
    private static Method unsafePutLongVolatile;      // Unsafe.putLongVolatile(Object, long, long)
    private static Method unsafePutCharVolatile;      // Unsafe.putCharVolatile(Object, long, char)
    private static Method unsafePutFloatVolatile;     // Unsafe.putFloatVolatile(Object, long, float)
    private static Method unsafePutDoubleVolatile;    // Unsafe.putDoubleVolatile(Object, long, double)
    private static boolean unsafeReady = false;

    /** One-shot warning so a recurring VarHandle failure does not spam the log. */
    private static final AtomicBoolean varHandleWarningLogged = new AtomicBoolean(false);

    /**
     * Build the polymorphic {@code MethodHandle} for {@code VarHandle.set}. VarHandle
     * access-mode methods are signature-polymorphic (native, declared as
     * {@code set(Object... args)}), so {@code Method.invoke} on them goes through the
     * native stub path and cannot perform the polymorphic dispatch - it fails with
     * "argument type mismatch" / UOE. A handle obtained via
     * {@code Lookup.findVirtual(VarHandle.class, "set", methodType(void.class, Object[].class))}
     * is exactly the handle the invokedynamic bootstrap uses for such methods and
     * dispatches to the actual access mode; it serves both the static
     * ({@code set(value)}) and instance ({@code set(receiver, value)}) forms.
     *
     * <p>The handle itself is signature-polymorphic, so it cannot be invoked via
     * {@code Method.invoke} on {@code MethodHandle.invoke} (also signature-polymorphic);
     * it is executed with {@code MethodHandle.invokeWithArguments(Object...)}, a regular
     * (non-polymorphic) method that performs the dispatch internally and is safe to call
     * reflectively.
     */
    private static Object getVarHandleSetHandle(Object privLookup) throws Exception
    {
        if (varHandleSetHandle == null)
        {
            Object methodType = methodTypeMethod.invoke(null, void.class, new Class[] {Object[].class});
            varHandleSetHandle = findVirtual.invoke(privLookup, Class.forName("java.lang.invoke.VarHandle"), "set", methodType);
        }
        return varHandleSetHandle;
    }

    private static void initVarHandle()
    {
        if (varHandleReady)
        {
            return;
        }
        try
        {
            Class<?> methodHandles = Class.forName("java.lang.invoke.MethodHandles");
            Class<?> lookupClass = Class.forName("java.lang.invoke.MethodHandles$Lookup");
            Class<?> varHandleClass = Class.forName("java.lang.invoke.VarHandle");
            Class<?> methodTypeClass = Class.forName("java.lang.invoke.MethodType");
            Class<?> methodHandleClass = Class.forName("java.lang.invoke.MethodHandle");
            lookupMethod = methodHandles.getMethod("lookup");
            privateLookupIn = methodHandles.getMethod("privateLookupIn", Class.class, lookupClass);
            findVarHandle = lookupClass.getMethod("findVarHandle", Class.class, String.class, Class.class);
            findStaticVarHandle = lookupClass.getMethod("findStaticVarHandle", Class.class, String.class, Class.class);
            findVirtual = lookupClass.getMethod("findVirtual", Class.class, String.class, methodTypeClass);
            methodTypeMethod = methodTypeClass.getMethod("methodType", Class.class, Class[].class);
            // MethodHandle.invoke is signature-polymorphic (native + varargs) and cannot be
            // called reflectively; invokeWithArguments is a regular method that dispatches
            // the polymorphic handle internally and is reflectively safe.
            methodHandleInvoke = methodHandleClass.getMethod("invokeWithArguments", Object[].class);
            varHandleReady = true;
        }
        catch (Throwable t)
        {
            // VarHandle API incomplete (e.g. a method could not be resolved on this
            // JDK): treat as unavailable and use the Unsafe/legacy paths, but keep
            // the reason visible so the fallback can be diagnosed.
            varHandleInitFailure = t;
            lookupMethod = null;
            privateLookupIn = null;
            findVarHandle = null;
            findStaticVarHandle = null;
            findVirtual = null;
            methodTypeMethod = null;
            methodHandleInvoke = null;
            varHandleSetHandle = null;
        }
    }

    private static void initUnsafe()
    {
        if (unsafeReady)
        {
            return;
        }
        unsafeReady = true;
        try
        {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            unsafeInstance = theUnsafe.get(null);
            unsafeStaticFieldOffset = unsafeClass.getMethod("staticFieldOffset", Field.class);
            unsafeStaticFieldBase = unsafeClass.getMethod("staticFieldBase", Field.class);
            unsafeObjectFieldOffset = unsafeClass.getMethod("objectFieldOffset", Field.class);
            unsafePutObjectVolatile = unsafeClass.getMethod("putObjectVolatile", Object.class, long.class, Object.class);
            unsafeAllocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
            unsafePutBooleanVolatile = unsafeClass.getMethod("putBooleanVolatile", Object.class, long.class, boolean.class);
            unsafePutByteVolatile = unsafeClass.getMethod("putByteVolatile", Object.class, long.class, byte.class);
            unsafePutShortVolatile = unsafeClass.getMethod("putShortVolatile", Object.class, long.class, short.class);
            unsafePutIntVolatile = unsafeClass.getMethod("putIntVolatile", Object.class, long.class, int.class);
            unsafePutLongVolatile = unsafeClass.getMethod("putLongVolatile", Object.class, long.class, long.class);
            unsafePutCharVolatile = unsafeClass.getMethod("putCharVolatile", Object.class, long.class, char.class);
            unsafePutFloatVolatile = unsafeClass.getMethod("putFloatVolatile", Object.class, long.class, float.class);
            unsafePutDoubleVolatile = unsafeClass.getMethod("putDoubleVolatile", Object.class, long.class, double.class);
        }
        catch (Throwable ignored)
        {
            // Unsafe unavailable; VarHandle and legacy paths are the remaining options.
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
        initUnsafe();
        Throwable varHandleFailure = null;

        if (privateLookupIn != null && lookupMethod != null && findStaticVarHandle != null && findVirtual != null && methodHandleInvoke != null)
        {
            try
            {
                field.setAccessible(true);
                Class<?> declaring = field.getDeclaringClass();
                Object lookup = lookupMethod.invoke(null);
                Object privLookup = privateLookupIn.invoke(null, declaring, lookup);
                Object varHandle = findStaticVarHandle.invoke(privLookup, declaring, field.getName(), field.getType());
                methodHandleInvoke.invoke(getVarHandleSetHandle(privLookup), varHandle, new Object[] {value});
                return;
            }
            catch (Throwable t)
            {
                // Remember why the VarHandle path failed; try the Unsafe fallback next.
                varHandleFailure = t;
            }
        }

        if (unsafeInstance != null)
        {
            warnOnce(varHandleFailure);
            try
            {
                Object base = unsafeStaticFieldBase.invoke(unsafeInstance, field);
                long offset = (Long) unsafeStaticFieldOffset.invoke(unsafeInstance, field);
                unsafePutObjectVolatile.invoke(unsafeInstance, base, offset, value);
                return;
            }
            catch (Throwable unsafeFailure)
            {
                Exception e = new IllegalAccessException("FieldWritable: unable to write static field " + field
                        + (varHandleFailure != null
                                ? " (VarHandle: " + varHandleFailure.getClass().getName() + ": " + varHandleFailure.getMessage() + ")"
                                : " (VarHandle unavailable)")
                        + " (Unsafe: " + unsafeFailure.getClass().getName() + ": " + unsafeFailure.getMessage() + ")");
                e.initCause(unsafeFailure);
                if (varHandleFailure != null)
                {
                    e.addSuppressed(varHandleFailure);
                }
                throw e;
            }
        }

        // Neither VarHandle nor Unsafe is available; fall back to the Java 8 trick,
        // which is the only remaining mechanism (and the only one that works on Java 8).
        setFieldLegacy(field, null, value);
        if (varHandleFailure != null)
        {
            Exception e = new IllegalAccessException("FieldWritable: static field write succeeded only via the Java 8 modifiers path; VarHandle failed with "
                    + varHandleFailure.getClass().getName() + ": " + varHandleFailure.getMessage());
            e.initCause(varHandleFailure);
            throw e;
        }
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
        initUnsafe();
        Throwable varHandleFailure = null;

        if (privateLookupIn != null && lookupMethod != null && findVarHandle != null && findVirtual != null && methodHandleInvoke != null)
        {
            try
            {
                field.setAccessible(true);
                Class<?> declaring = field.getDeclaringClass();
                Object lookup = lookupMethod.invoke(null);
                Object privLookup = privateLookupIn.invoke(null, declaring, lookup);
                Object varHandle = findVarHandle.invoke(privLookup, declaring, field.getName(), field.getType());
                methodHandleInvoke.invoke(getVarHandleSetHandle(privLookup), varHandle, new Object[] {target, value});
                return;
            }
            catch (Throwable t)
            {
                // Remember why the VarHandle path failed; try the Unsafe fallback next.
                varHandleFailure = t;
            }
        }

        if (unsafeInstance != null)
        {
            warnOnce(varHandleFailure);
            try
            {
                long offset = (Long) unsafeObjectFieldOffset.invoke(unsafeInstance, field);
                writeTyped(unsafeInstance, field, target, offset, value);
                return;
            }
            catch (Throwable unsafeFailure)
            {
                Exception e = new IllegalAccessException("FieldWritable: unable to write instance field " + field
                        + " on target " + target
                        + (varHandleFailure != null
                                ? " (VarHandle: " + varHandleFailure.getClass().getName() + ": " + varHandleFailure.getMessage() + ")"
                                : " (VarHandle unavailable)")
                        + " (Unsafe: " + unsafeFailure.getClass().getName() + ": " + unsafeFailure.getMessage() + ")");
                e.initCause(unsafeFailure);
                if (varHandleFailure != null)
                {
                    e.addSuppressed(varHandleFailure);
                }
                throw e;
            }
        }

        setFieldLegacy(field, target, value);
        if (varHandleFailure != null)
        {
            Exception e = new IllegalAccessException("FieldWritable: instance field write succeeded only via the Java 8 modifiers path; VarHandle failed with "
                    + varHandleFailure.getClass().getName() + ": " + varHandleFailure.getMessage());
            e.initCause(varHandleFailure);
            throw e;
        }
    }

    /**
     * Write a value into a field at the given object offset, dispatching on the
     * field's declared type. Unsafe memory writes must use the typed variant for
     * primitives: a plain putObject would write a reference into primitive storage
     * and corrupt the value.
     */
    private static void writeTyped(Object unsafeInstance, Field field, Object target, long offset, Object value) throws Exception
    {
        Class<?> type = field.getType();
        if (type == boolean.class)
        {
            unsafePutBooleanVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == byte.class)
        {
            unsafePutByteVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == short.class)
        {
            unsafePutShortVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == int.class)
        {
            unsafePutIntVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == long.class)
        {
            unsafePutLongVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == char.class)
        {
            unsafePutCharVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == float.class)
        {
            unsafePutFloatVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else if (type == double.class)
        {
            unsafePutDoubleVolatile.invoke(unsafeInstance, target, offset, value);
        }
        else
        {
            unsafePutObjectVolatile.invoke(unsafeInstance, target, offset, value);
        }
    }

    /**
     * Allocate an instance of a class without calling any constructor, including
     * enum classes. This is the supported workaround for the Java 17+ restriction
     * on reflectively creating enum objects (Constructor.newInstance throws
     * "Cannot reflectively create enum objects" for enums, and the
     * ReflectionFactory-generated constructor no longer carries a pre-installed
     * accessor on Java 27, so the check still fires). The caller is responsible
     * for initializing the instance's fields (use {@link #setInstanceField}).
     *
     * @param clazz the class to instantiate
     * @return a new instance, uninitialized
     * @throws Exception if the allocation fails
     */
    public static Object allocateInstance(Class<?> clazz) throws Exception
    {
        initUnsafe();
        if (unsafeInstance == null)
        {
            throw new IllegalAccessException("FieldWritable: sun.misc.Unsafe unavailable; cannot allocate instance of " + clazz.getName());
        }
        return unsafeAllocateInstance.invoke(unsafeInstance, clazz);
    }

    private static void warnOnce(Throwable varHandleFailure)
    {
        if (varHandleWarningLogged.compareAndSet(false, true))
        {
            Throwable initFailure = varHandleInitFailure != null ? varHandleInitFailure : varHandleFailure;
            System.err.println("[FieldWritable] Using deprecated sun.misc.Unsafe field writes "
                    + (initFailure != null
                            ? "(VarHandle unavailable or failed: " + initFailure.getClass().getName() + ": " + initFailure.getMessage() + ")"
                            : "(VarHandle API unavailable on this JVM)")
                    + ".");
        }
    }

    /**
     * Java 8 fallback: strip the FINAL modifier via the modifiers field and set directly.
     * Only functional on Java 8-11; on Java 12+ the modifiers field no longer exists and the
     * VarHandle/Unsafe paths above are required, so this is never reached there.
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
