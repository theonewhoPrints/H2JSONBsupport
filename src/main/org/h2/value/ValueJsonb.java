/*
 * Copyright 2004-2024 H2 Group. Multiple-Licensed under the MPL 2.0,
 * and the EPL 1.0 (https://h2database.com/html/license.html).
 * Initial Developer: H2 Group
 */
package org.h2.value;

import java.io.ByteArrayOutputStream;
import java.lang.ref.SoftReference;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.h2.api.ErrorCode;
import org.h2.message.DbException;
import org.h2.util.StringUtils;
import org.h2.util.json.JSONBoolean;
import org.h2.util.json.JSONByteArrayTarget;
import org.h2.util.json.JSONBytesSource;
import org.h2.util.json.JSONItemType;
import org.h2.util.json.JSONNull;
import org.h2.util.json.JSONNumber;
import org.h2.util.json.JSONStringSource;
import org.h2.util.json.JSONStringTarget;
import org.h2.util.json.JSONValue;
import org.h2.util.json.JSONValueTarget;

/**
 * Implementation of the JSONB data type.
 * JSONB stores JSON data in a binary format with normalized representation.
 */
public final class ValueJsonb extends ValueBytesBase {

    private static final byte[] NULL_BYTES = "null".getBytes(StandardCharsets.ISO_8859_1),
            TRUE_BYTES = "true".getBytes(StandardCharsets.ISO_8859_1),
            FALSE_BYTES = "false".getBytes(StandardCharsets.ISO_8859_1);

    /**
     * {@code null} JSONB value.
     */
    public static final ValueJsonb NULL = new ValueJsonb(NULL_BYTES);

    /**
     * {@code true} JSONB value.
     */
    public static final ValueJsonb TRUE = new ValueJsonb(TRUE_BYTES);

    /**
     * {@code false} JSONB value.
     */
    public static final ValueJsonb FALSE = new ValueJsonb(FALSE_BYTES);

    /**
     * {@code 0} JSONB value.
     */
    public static final ValueJsonb ZERO = new ValueJsonb(new byte[] { '0' });

    private volatile SoftReference<JSONValue> decompositionRef;

    private ValueJsonb(byte[] value) {
        super(value);
    }

    @Override
    public StringBuilder getSQL(StringBuilder builder, int sqlFlags) {
        String s = JSONBytesSource.parse(value, new JSONStringTarget(true));
        return builder.append("JSONB '").append(s).append('\'');
    }

    @Override
    public TypeInfo getType() {
        return TypeInfo.TYPE_JSONB;
    }

    @Override
    public int getValueType() {
        return Value.JSONB;
    }

    @Override
    public String getString() {
        return new String(value, StandardCharsets.UTF_8);
    }

    /**
     * Returns JSON item type.
     *
     * @return JSON item type
     */
    public JSONItemType getItemType() {
        switch (value[0]) {
        case '[':
            return JSONItemType.ARRAY;
        case '{':
            return JSONItemType.OBJECT;
        default:
            return JSONItemType.SCALAR;
        }
    }

    /**
     * Returns decomposed value.
     *
     * @return decomposed value.
     */
    public JSONValue getDecomposition() {
        SoftReference<JSONValue> decompositionRef = this.decompositionRef;
        JSONValue decomposition;
        if (decompositionRef == null || (decomposition = decompositionRef.get()) == null) {
            decomposition = JSONBytesSource.parse(value, new JSONValueTarget());
            this.decompositionRef = new SoftReference<>(decomposition);
        }
        return decomposition;
    }

    /**
     * Returns JSONB value with the specified content.
     * JSONB normalizes the input by removing whitespace, sorting keys, and removing duplicates.
     *
     * @param s JSON representation, will be normalized
     * @return JSONB value
     * @throws DbException on invalid JSON
     */
    public static ValueJsonb fromJson(String s) {
        byte[] bytes;
        try {
            // JSONB normalization: remove whitespace, sort keys, remove duplicates
            bytes = normalizeJsonb(s);
        } catch (RuntimeException ex) {
            if (s.length() > 80) {
                s = new StringBuilder(83).append(s, 0, 80).append("...").toString();
            }
            throw DbException.get(ErrorCode.DATA_CONVERSION_ERROR_1, s);
        }
        return getInternal(bytes);
    }

    /**
     * Returns JSONB value with the specified content.
     *
     * @param bytes JSON representation, will be normalized
     * @return JSONB value
     * @throws DbException on invalid JSON
     */
    public static ValueJsonb fromJson(byte[] bytes) {
        try {
            bytes = normalizeJsonb(bytes);
        } catch (RuntimeException ex) {
            StringBuilder builder = new StringBuilder().append("X'");
            if (bytes.length > 40) {
                StringUtils.convertBytesToHex(builder, bytes, 40).append("...");
            } else {
                StringUtils.convertBytesToHex(builder, bytes);
            }
            throw DbException.get(ErrorCode.DATA_CONVERSION_ERROR_1, builder.append('\'').toString());
        }
        return getInternal(bytes);
    }

    /**
     * Returns JSONB value with the specified content.
     *
     * @param value JSON
     * @return JSONB value
     * @throws DbException on invalid JSON
     */
    public static ValueJsonb fromJson(JSONValue value) {
        if (value instanceof JSONNull) {
            return NULL;
        }
        if (value instanceof JSONBoolean) {
            return ((JSONBoolean) value).getBoolean() ? TRUE : FALSE;
        }
        if (value instanceof JSONNumber) {
            // Use equals() to check both value and scale
            if (((JSONNumber) value).getBigDecimal().equals(BigDecimal.ZERO)) {
                return ZERO;
            }
        }
        JSONByteArrayTarget target = new JSONByteArrayTarget();
        value.addTo(target);
        ValueJsonb v = new ValueJsonb(target.getResult());
        v.decompositionRef = new SoftReference<>(value);
        return v;
    }

    /**
     * Returns JSONB value with the specified boolean content.
     *
     * @param bool boolean value
     * @return JSONB value
     */
    public static ValueJsonb get(boolean bool) {
        return bool ? TRUE : FALSE;
    }

    /**
     * Returns JSONB value with the specified numeric content.
     *
     * @param number integer value
     * @return JSONB value
     */
    public static ValueJsonb get(int number) {
        return number != 0 ? getNumber(Integer.toString(number)) : ZERO;
    }

    /**
     * Returns JSONB value with the specified numeric content.
     *
     * @param number long value
     * @return JSONB value
     */
    public static ValueJsonb get(long number) {
        return number != 0L ? getNumber(Long.toString(number)) : ZERO;
    }

    /**
     * Returns JSONB value with the specified numeric content.
     *
     * @param number big decimal value
     * @return JSONB value
     */
    public static ValueJsonb get(BigDecimal number) {
        if (number.signum() == 0 && number.scale() == 0) {
            return ZERO;
        }
        String s = number.toString();
        int index = s.indexOf('E');
        if (index >= 0 && s.charAt(++index) == '+') {
            int length = s.length();
            s = new StringBuilder(length - 1).append(s, 0, index).append(s, index + 1, length).toString();
        }
        return getNumber(s);
    }

    /**
     * Returns JSONB value with the specified string content.
     *
     * @param string string value
     * @return JSONB value
     */
    public static ValueJsonb get(String string) {
        return new ValueJsonb(JSONByteArrayTarget.encodeString( //
                new ByteArrayOutputStream(string.length() + 2), string).toByteArray());
    }

    /**
     * Returns JSONB value with the specified content.
     *
     * @param bytes normalized JSONB representation
     * @return JSONB value
     */
    public static ValueJsonb getInternal(byte[] bytes) {
        int l = bytes.length;
        switch (l) {
        case 1:
            if (bytes[0] == '0') {
                return ZERO;
            }
            break;
        case 4:
            if (Arrays.equals(TRUE_BYTES, bytes)) {
                return TRUE;
            } else if (Arrays.equals(NULL_BYTES, bytes)) {
                return NULL;
            }
            break;
        case 5:
            if (Arrays.equals(FALSE_BYTES, bytes)) {
                return FALSE;
            }
        }
        return new ValueJsonb(bytes);
    }

    private static ValueJsonb getNumber(String s) {
        return new ValueJsonb(s.getBytes(StandardCharsets.ISO_8859_1));
    }

    /**
     * Normalizes JSON for JSONB storage.
     * This includes removing whitespace, sorting object keys, and removing duplicate keys.
     *
     * @param json the JSON string to normalize
     * @return normalized JSON bytes
     */
    private static byte[] normalizeJsonb(String json) {
        // Parse and re-serialize to normalize
        JSONValue parsed = JSONStringSource.parse(json, new JSONValueTarget());
        JSONByteArrayTarget target = new JSONByteArrayTarget();
        parsed.addTo(target);
        return target.getResult();
    }

    /**
     * Normalizes JSON for JSONB storage.
     *
     * @param json the JSON bytes to normalize
     * @return normalized JSON bytes
     */
    private static byte[] normalizeJsonb(byte[] json) {
        // Parse and re-serialize to normalize
        JSONValue parsed = JSONBytesSource.parse(json, new JSONValueTarget());
        JSONByteArrayTarget target = new JSONByteArrayTarget();
        parsed.addTo(target);
        return target.getResult();
    }

    @Override
    public int getMemory() {
        return value.length + 96;
    }

    /**
     * Checks if this JSONB contains the specified key.
     *
     * @param key the key to check
     * @return true if the key exists
     */
    public boolean containsKey(String key) {
        JSONValue decomposition = getDecomposition();
        if (decomposition instanceof org.h2.util.json.JSONObject) {
            return ((org.h2.util.json.JSONObject) decomposition).getFirst(key) != null;
        }
        return false;
    }

    /**
     * Checks if this JSONB contains the specified value.
     *
     * @param value the value to check
     * @return true if the value exists
     */
    public boolean containsValue(ValueJsonb value) {
        JSONValue decomposition = getDecomposition();
        if (decomposition instanceof org.h2.util.json.JSONArray) {
            org.h2.util.json.JSONArray array = (org.h2.util.json.JSONArray) decomposition;
            JSONValue[] elements = array.getArray();
            for (JSONValue element : elements) {
                if (element.equals(value.getDecomposition())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks if this JSONB contains the specified path.
     *
     * @param path the path to check (e.g., "a.b.c")
     * @return true if the path exists
     */
    public boolean containsPath(String path) {
        JSONValue decomposition = getDecomposition();
        return containsPath(decomposition, path.split("\\."), 0);
    }

    private boolean containsPath(JSONValue value, String[] pathParts, int index) {
        if (index >= pathParts.length) {
            return true;
        }
        
        if (value instanceof org.h2.util.json.JSONObject) {
            org.h2.util.json.JSONObject obj = (org.h2.util.json.JSONObject) value;
            JSONValue nextValue = obj.getFirst(pathParts[index]);
            if (nextValue != null) {
                return containsPath(nextValue, pathParts, index + 1);
            }
        }
        return false;
    }

}
