package it.unive.lisa.triage.encoding;

import it.unive.lisa.symbolic.SymbolicExpression;
import it.unive.lisa.symbolic.value.Identifier;
import it.unive.lisa.triage.model.HeapModel;
import it.unive.lisa.triage.model.HeapType;
import it.unive.lisa.triage.model.SharedValue;
import it.unive.lisa.triage.smt.Sort;
import it.unive.lisa.type.CharacterType;
import it.unive.lisa.type.Type;
import it.unive.lisa.type.TypeSystem;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * A policy deciding the SMT {@link Sort} used to encode program values. Values
 * of integral numeric types are encoded as mathematical integers (overflowing
 * operators wrap their results explicitly), booleans as booleans, strings as
 * strings, and floating point numbers of 32 or 64 bits as IEEE 754 floating
 * point numbers. Values of any other type (e.g., references), and values whose
 * type is unknown or not unique, are encoded through the {@link ValueSort}
 * datatype. Frontends whose floating point numbers are all 64-bits ones, but
 * whose types are 32-bits ones, can encode them all as 64-bits ones (see
 * {@link #withDoubleFloats()}).
 *
 * @author <a href="mailto:luca.negrini@unive.it">Luca Negrini</a>
 */
public class SortPolicy {

	private final Map<Identifier, Set<Type>> types;

	private final Collection<Type> programTypes;

	private final boolean floats;

	private final boolean doubleFloats;

	/**
	 * The declared type of the values of each field of the heap model, by the
	 * name of the identifier of its contents.
	 */
	private final Map<String, Type> fields;

	/**
	 * The type system of the program, deciding the instances of each type (see
	 * {@link #covers(Type, Sort)}), or {@code null} if unknown.
	 */
	private final TypeSystem typeSystem;

	/**
	 * Builds the policy, with no knowledge of the types of the program.
	 *
	 * @param types the runtime types that each identifier might have (an
	 *                  identifier with no types, or that is not in the map, is
	 *                  encoded through {@link ValueSort})
	 */
	public SortPolicy(
			Map<Identifier, Set<Type>> types) {
		this(types, null);
	}

	/**
	 * Builds the policy.
	 *
	 * @param types        the runtime types that each identifier might have (an
	 *                         identifier with no types, or that is not in the
	 *                         map, is encoded through {@link ValueSort})
	 * @param programTypes all the types of the program, used to decide whether
	 *                         a type covers all the values of a sort (can be
	 *                         {@code null} if unknown)
	 */
	public SortPolicy(
			Map<Identifier, Set<Type>> types,
			Collection<Type> programTypes) {
		this(types, programTypes, Collections.emptyMap(), true, false, null);
	}

	/**
	 * Builds the policy, where the contents of the fields of the heap model
	 * with the given declared types are encoded through the sorts of their
	 * types (see {@link #sortOf(Identifier)}).
	 *
	 * @param types        the runtime types that each identifier might have (an
	 *                         identifier with no types, or that is not in the
	 *                         map, is encoded through {@link ValueSort})
	 * @param programTypes all the types of the program, used to decide whether
	 *                         a type covers all the values of a sort (can be
	 *                         {@code null} if unknown)
	 * @param fields       the declared type of the values of each field of the
	 *                         heap model, by the name of the identifier of its
	 *                         contents (see {@link HeapModel#fieldTypes()})
	 */
	public SortPolicy(
			Map<Identifier, Set<Type>> types,
			Collection<Type> programTypes,
			Map<String, Type> fields) {
		this(types, programTypes, fields, true, false, null);
	}

	private SortPolicy(
			Map<Identifier, Set<Type>> types,
			Collection<Type> programTypes,
			Map<String, Type> fields,
			boolean floats,
			boolean doubleFloats,
			TypeSystem typeSystem) {
		this.typeSystem = typeSystem;
		this.fields = fields;
		this.floats = floats;
		this.doubleFloats = doubleFloats;
		this.types = types;
		this.programTypes = programTypes;
	}

	/**
	 * Yields a policy deciding the same sorts as this one, that decides the
	 * instances of the types through the given type system (see
	 * {@link #covers(Type, Sort)}).
	 *
	 * @param typeSystem the type system of the program
	 *
	 * @return the policy
	 */
	public SortPolicy withTypeSystem(
			TypeSystem typeSystem) {
		return new SortPolicy(types, programTypes, fields, floats, doubleFloats, typeSystem);
	}

	/**
	 * Yields {@code true} if every value encoded with the given sort is an
	 * instance of the given type (see
	 * {@link it.unive.lisa.symbolic.value.operator.binary.TypeCheck}), that is,
	 * if all the types of the program encoded with that sort are instances of
	 * the given one (e.g., if {@code int} is the only integral type of the
	 * program, it covers all integer values, while a {@code long} does not
	 * cover them if the program has {@code int}s, that can be assigned to a
	 * {@code long} but are not {@code long}s). The instances are decided by the
	 * type system, if known, and by assignability otherwise. Yields
	 * {@code false} if the types of the program are unknown.
	 *
	 * @param target the type
	 * @param sort   the sort, that must not be {@link ValueSort#SORT}
	 *
	 * @return whether or not the type covers the sort
	 */
	public boolean covers(
			Type target,
			Sort sort) {
		if (programTypes == null)
			return false;
		Set<Type> instances = typeSystem == null ? null : target.allInstances(typeSystem);
		boolean any = false;
		for (Type t : programTypes)
			if (sortOf(t).equals(sort)) {
				if (instances != null ? !instances.contains(t) : !t.canBeAssignedTo(target))
					return false;
				any = true;
			}
		return any;
	}

	/**
	 * Yields the sort used to encode values of the given type.
	 *
	 * @param type the type
	 *
	 * @return the sort
	 */
	public Sort sortOf(
			Type type) {
		if (type instanceof HeapType)
			return ((HeapType) type).getSort();
		if (isIntegral(type))
			return Sort.INT;
		if (floats && doubleFloats && isFloat(type))
			return Sort.FLOAT64;
		if (floats && type.isNumericType() && type.asNumericType().is32Bits())
			return Sort.FLOAT32;
		if (floats && type.isNumericType() && type.asNumericType().is64Bits())
			return Sort.FLOAT64;
		if (type.isBooleanType())
			return Sort.BOOL;
		if (type.isStringType())
			return Sort.STRING;
		return ValueSort.SORT;
	}

	/**
	 * Yields the sort used to encode values of any of the given types, that is,
	 * the sort of all of them if they agree, or {@link ValueSort#SORT}
	 * otherwise.
	 *
	 * @param types the types
	 *
	 * @return the sort
	 */
	public Sort sortOf(
			Collection<Type> types) {
		Sort sort = null;
		for (Type t : types) {
			Sort s = sortOf(t);
			if (sort == null)
				sort = s;
			else if (!sort.equals(s))
				return ValueSort.SORT;
		}
		return sort == null ? ValueSort.SORT : sort;
	}

	/**
	 * Yields the sort used to encode the values of the given identifier.
	 *
	 * @param id the identifier
	 *
	 * @return the sort
	 */
	public Sort sortOf(
			Identifier id) {
		if (id instanceof SharedValue)
			// encoded as the values of the identifier it names
			return sortOf(((SharedValue) id).getNamed());
		if (id.getStaticType() == HeapType.FIELD) {
			// the values of a field whose declared type has a sort of its own
			// can only be values of that sort
			Type declared = fields.get(id.getName());
			Sort element = declared == null ? ValueSort.SORT : sortOf(declared);
			if (!element.equals(ValueSort.SORT))
				return Sort.array(Sort.INT, element);
		}
		if (id.getStaticType() instanceof HeapType)
			return ((HeapType) id.getStaticType()).getSort();
		Set<Type> ts = types.get(id);
		if (ts == null || ts.isEmpty())
			return ValueSort.SORT;
		return sortOf(ts);
	}

	/**
	 * Yields a policy deciding the same sorts as this one, except that floating
	 * point numbers are not encoded as such, but as opaque values of the
	 * {@link ValueSort} datatype (whose meaning is not modeled), and the
	 * constructors of floating point values of {@link ValueSort} are not used.
	 *
	 * @return the policy
	 */
	public SortPolicy withoutFloats() {
		return new SortPolicy(types, programTypes, fields, false, doubleFloats, typeSystem);
	}

	/**
	 * Yields a policy deciding the same sorts as this one, except that the
	 * values of all floating point types are encoded as 64-bits floating point
	 * numbers ({@link Sort#FLOAT64}), whatever their width: this is meant for
	 * frontends whose floating point numbers are all 64-bits ones, but whose
	 * types do not tell (e.g., using 32-bits types for them).
	 *
	 * @return the policy
	 */
	public SortPolicy withDoubleFloats() {
		return new SortPolicy(types, programTypes, fields, floats, true, typeSystem);
	}

	/**
	 * Yields {@code true} if the values of all floating point types are encoded
	 * as 64-bits floating point numbers (see {@link #withDoubleFloats()}).
	 *
	 * @return whether or not all floating point numbers are 64-bits ones
	 */
	public boolean encodesDoubleFloats() {
		return doubleFloats;
	}

	/**
	 * Yields {@code true} if floating point numbers are encoded as such (see
	 * {@link #withoutFloats()}).
	 *
	 * @return whether or not floating point numbers are encoded
	 */
	public boolean encodesFloats() {
		return floats;
	}

	/**
	 * Yields {@code true} if the given identifier might hold floating point
	 * numbers, according to its runtime types.
	 *
	 * @param id the identifier
	 *
	 * @return whether or not the identifier might hold floating point numbers
	 */
	public boolean mayBeFloat(
			Identifier id) {
		if (id instanceof SharedValue)
			return mayBeFloat(((SharedValue) id).getNamed());
		Set<Type> ts = types.get(id);
		return ts != null && ts.stream().anyMatch(SortPolicy::isFloat);
	}

	/**
	 * Yields {@code true} if the given identifier only holds floating point
	 * numbers, according to its runtime types (or to its static type, if they
	 * are not known).
	 *
	 * @param id the identifier
	 *
	 * @return whether or not the identifier only holds floating point numbers
	 */
	public boolean holdsOnlyFloats(
			Identifier id) {
		if (id instanceof SharedValue)
			return holdsOnlyFloats(((SharedValue) id).getNamed());
		Set<Type> ts = types.get(id);
		if (ts == null || ts.isEmpty())
			return isFloat(id.getStaticType());
		return ts.stream().allMatch(SortPolicy::isFloat);
	}

	/**
	 * Yields {@code true} if the given type is a floating point type.
	 *
	 * @param type the type
	 *
	 * @return whether or not the type is a floating point type
	 */
	public static boolean isFloat(
			Type type) {
		return type.isNumericType() && !isIntegral(type);
	}

	/**
	 * Yields {@code true} if the values of the given type are integers: the
	 * ones of integral numeric types, and characters (whose types might be
	 * numeric types that are not integral ones).
	 *
	 * @param type the type
	 *
	 * @return whether or not the values of the type are integers
	 */
	public static boolean isIntegral(
			Type type) {
		return type.isNumericType() && (type.asNumericType().isIntegral() || type instanceof CharacterType);
	}

	/**
	 * Yields {@code true} if the given expression might be encoded as an opaque
	 * value of the {@link ValueSort} datatype, that is, if its type is unknown,
	 * or if it is a floating point type.
	 *
	 * @param expression the expression
	 *
	 * @return whether or not the expression might be encoded as an opaque value
	 */
	public boolean mayBeOpaque(
			SymbolicExpression expression) {
		if (expression instanceof SharedValue)
			return mayBeOpaque(((SharedValue) expression).getNamed());
		if (expression instanceof Identifier) {
			Set<Type> ts = types.get(expression);
			if (ts != null && !ts.isEmpty())
				return ts.stream().anyMatch(SortPolicy::mayBeOpaque);
		}
		return mayBeOpaque(expression.getStaticType());
	}

	private static boolean mayBeOpaque(
			Type type) {
		return type.isUntyped() || isFloat(type);
	}
}
