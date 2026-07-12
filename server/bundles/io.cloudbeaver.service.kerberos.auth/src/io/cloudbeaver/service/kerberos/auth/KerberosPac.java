/*
 * DBeaver - Universal Database Manager
 * Copyright (C) 2010-2026 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.cloudbeaver.service.kerberos.auth;

import com.sun.security.jgss.AuthorizationDataEntry;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.Log;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Minimal parser for the AD PAC (Privilege Attribute Certificate) carried in a Kerberos
 * ticket, extracting the group membership as SID strings.
 *
 * Path: authorization data (AD-IF-RELEVANT, type 1) -> AD-WIN2K-PAC (type 128) ->
 * PACTYPE buffers -> PAC_LOGON_INFO (ulType 1) -> NDR "type serialization v1" ->
 * KERB_VALIDATION_INFO. We pull the primary domain SID + group RIDs (built into full
 * SIDs) and the ExtraSids (already full SIDs). References: MS-PAC, MS-RPCE §2.2.6.
 */
public final class KerberosPac {

    private static final Log log = Log.getLog(KerberosPac.class);

    private static final int AD_IF_RELEVANT = 1;
    private static final int AD_WIN2K_PAC = 128;
    private static final int PAC_LOGON_INFO = 1;

    private KerberosPac() {
    }

    /** Parsed subset of the PAC we care about: group SIDs and the account full/display name. */
    public static final class PacInfo {
        public final List<String> groupSids;
        public final String fullName;

        PacInfo(List<String> groupSids, String fullName) {
            this.groupSids = groupSids;
            this.fullName = fullName;
        }

        static PacInfo empty() {
            return new PacInfo(List.of(), null);
        }
    }

    @NotNull
    public static PacInfo parse(AuthorizationDataEntry[] entries) {
        if (entries == null) {
            return PacInfo.empty();
        }
        byte[] pac = null;
        for (AuthorizationDataEntry e : entries) {
            if (e.getType() == AD_WIN2K_PAC) {
                pac = e.getData();
                break;
            }
            if (e.getType() == AD_IF_RELEVANT) {
                byte[] inner = findPacInIfRelevant(e.getData());
                if (inner != null) {
                    pac = inner;
                    break;
                }
            }
        }
        if (pac == null) {
            log.debug("Kerberos PAC: no AD-WIN2K-PAC in authorization data");
            return PacInfo.empty();
        }
        try {
            byte[] logonInfo = extractPacBuffer(pac, PAC_LOGON_INFO);
            if (logonInfo == null) {
                log.debug("Kerberos PAC: no PAC_LOGON_INFO buffer");
                return PacInfo.empty();
            }
            return parseLogonInfo(logonInfo);
        } catch (Exception ex) {
            log.debug("Kerberos PAC parse error (hex=" + toHex(pac) + "): " + ex);
            return PacInfo.empty();
        }
    }

    /** DER-parse AD-IF-RELEVANT (AuthorizationData SEQUENCE OF { [0] type, [1] data }) for type 128. */
    private static byte[] findPacInIfRelevant(byte[] data) {
        try {
            Der der = new Der(data);
            int seqEnd = der.readSeqHeader();               // outer SEQUENCE OF
            while (der.pos < seqEnd) {
                int elemEnd = der.readSeqHeader();          // SEQUENCE (ad element)
                int type = -1;
                byte[] adData = null;
                while (der.pos < elemEnd) {
                    int tag = der.readByte() & 0xff;
                    int len = der.readLen();
                    int contentEnd = der.pos + len;
                    if (tag == 0xA0) {                      // [0] ad-type INTEGER
                        int itag = der.readByte() & 0xff;
                        int ilen = der.readLen();
                        type = (int) der.readIntValue(ilen);
                    } else if (tag == 0xA1) {               // [1] ad-data OCTET STRING
                        int otag = der.readByte() & 0xff;
                        int olen = der.readLen();
                        adData = der.readBytes(olen);
                    } else {
                        der.pos = contentEnd;
                    }
                    der.pos = contentEnd;
                }
                if (type == AD_WIN2K_PAC && adData != null) {
                    return adData;
                }
                if (type == AD_IF_RELEVANT && adData != null) {
                    byte[] nested = findPacInIfRelevant(adData);
                    if (nested != null) {
                        return nested;
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Kerberos PAC: AD-IF-RELEVANT parse error: " + e.getMessage());
        }
        return null;
    }

    /** PACTYPE: cBuffers(u32), Version(u32), [ulType(u32), cbBufferSize(u32), Offset(u64)] x N. */
    private static byte[] extractPacBuffer(byte[] pac, int wantType) {
        Le r = new Le(pac, 0);
        long cBuffers = r.u32();
        r.u32(); // version
        for (long i = 0; i < cBuffers; i++) {
            long ulType = r.u32();
            long cbSize = r.u32();
            long offset = r.u64();
            if (ulType == wantType) {
                byte[] out = new byte[(int) cbSize];
                System.arraycopy(pac, (int) offset, out, 0, (int) cbSize);
                return out;
            }
        }
        return null;
    }

    /**
     * NDR-parse KERB_VALIDATION_INFO. Reads the fixed struct (recording pointer referents
     * and GroupCount/SidCount), then the deferred pointer targets in pointer order, pulling
     * the group RIDs, the domain SID and the ExtraSids.
     */
    private static PacInfo parseLogonInfo(byte[] buf) {
        // Type Serialization v1: common header (8) + private header (8), then NDR body.
        // Alignment origin is the start of the NDR body (offset 16).
        Ndr n = new Ndr(buf, 16, 16);
        n.u32();                 // root referent id (unique pointer to the struct)
        // The struct follows immediately at NDR offset 4; do NOT align to 8 — FILETIME is
        // {u32 low, u32 high} (alignment 4), and we are already 4-aligned.

        // Fixed part
        n.skip(6 * 8);           // 6 FILETIMEs (Logon/Logoff/KickOff/PwdLastSet/PwdCanChange/PwdMustChange)
        RpcString effectiveName = n.rpcString();
        RpcString fullName = n.rpcString();
        RpcString logonScript = n.rpcString();
        RpcString profilePath = n.rpcString();
        RpcString homeDir = n.rpcString();
        RpcString homeDrive = n.rpcString();
        n.u16();                 // LogonCount
        n.u16();                 // BadPasswordCount
        n.u32();                 // UserId (RID)
        n.u32();                 // PrimaryGroupId (RID)
        long groupCount = n.u32();
        long groupIdsPtr = n.u32();
        n.u32();                 // UserFlags
        n.skip(16);              // UserSessionKey
        RpcString logonServer = n.rpcString();
        RpcString logonDomainName = n.rpcString();
        long logonDomainIdPtr = n.u32();
        n.skip(8);               // Reserved1[2]
        n.u32();                 // UserAccountControl
        n.u32();                 // SubAuthStatus
        n.skip(8);               // LastSuccessfulILogon
        n.skip(8);               // LastFailedILogon
        n.u32();                 // FailedILogonCount
        n.u32();                 // Reserved3
        long sidCount = n.u32();
        long extraSidsPtr = n.u32();
        // (ResourceGroupDomainSid ptr / ResourceGroupCount / ResourceGroupIds ptr follow —
        //  we don't need them, and we stop reading before the deferred part reaches them.)
        n.u32();                 // ResourceGroupDomainSid ptr
        n.u32();                 // ResourceGroupCount
        n.u32();                 // ResourceGroupIds ptr

        // Deferred data, in pointer order. We read EffectiveName + FullName, skip the rest.
        if (effectiveName.ptr != 0) n.readConformantVaryingWchar();
        String fullNameValue = fullName.ptr != 0 ? n.readConformantVaryingWchar() : null;
        if (logonScript.ptr != 0) n.skipConformantVaryingWchar();
        if (profilePath.ptr != 0) n.skipConformantVaryingWchar();
        if (homeDir.ptr != 0) n.skipConformantVaryingWchar();
        if (homeDrive.ptr != 0) n.skipConformantVaryingWchar();

        long[] groupRids = new long[0];
        if (groupIdsPtr != 0) {
            n.align(4);
            long maxCount = n.u32();      // conformant size
            groupRids = new long[(int) groupCount];
            for (int i = 0; i < groupCount; i++) {
                groupRids[i] = n.u32();   // RelativeId
                n.u32();                  // Attributes
            }
            // consume any extra conformant slots beyond groupCount (normally maxCount==groupCount)
            for (long i = groupCount; i < maxCount; i++) {
                n.u32();
                n.u32();
            }
        }

        if (logonServer.ptr != 0) n.skipConformantVaryingWchar();
        if (logonDomainName.ptr != 0) n.skipConformantVaryingWchar();

        String domainSid = null;
        if (logonDomainIdPtr != 0) {
            domainSid = n.sid();
        }

        List<String> extraSids = new ArrayList<>();
        if (extraSidsPtr != 0) {
            n.align(4);
            long maxCount = n.u32();      // conformant size of the KERB_SID_AND_ATTRIBUTES array
            long[] sidPtrs = new long[(int) sidCount];
            for (int i = 0; i < sidCount; i++) {
                sidPtrs[i] = n.u32();     // Sid pointer
                n.u32();                  // Attributes
            }
            for (long i = sidCount; i < maxCount; i++) {
                n.u32();
                n.u32();
            }
            for (int i = 0; i < sidCount; i++) {
                if (sidPtrs[i] != 0) {
                    extraSids.add(n.sid());
                }
            }
        }

        Set<String> result = new LinkedHashSet<>();
        if (domainSid != null) {
            for (long rid : groupRids) {
                result.add(domainSid + "-" + rid);
            }
        }
        result.addAll(extraSids);
        return new PacInfo(new ArrayList<>(result),
            fullNameValue == null || fullNameValue.isEmpty() ? null : fullNameValue);
    }

    // ---- helpers ----

    /** RPC_UNICODE_STRING fixed part: Length(u16), MaxLength(u16), Buffer(ptr u32). */
    private static final class RpcString {
        final long ptr;
        RpcString(long ptr) {
            this.ptr = ptr;
        }
    }

    /** Little-endian sequential reader (for the PACTYPE header). */
    private static final class Le {
        final byte[] b;
        int pos;
        Le(byte[] b, int pos) {
            this.b = b;
            this.pos = pos;
        }
        long u32() {
            long v = (b[pos] & 0xffL) | ((b[pos + 1] & 0xffL) << 8)
                | ((b[pos + 2] & 0xffL) << 16) | ((b[pos + 3] & 0xffL) << 24);
            pos += 4;
            return v;
        }
        long u64() {
            long lo = u32();
            long hi = u32();
            return lo | (hi << 32);
        }
    }

    /** NDR reader (little-endian) with alignment relative to {@code base}. */
    private static final class Ndr {
        final byte[] b;
        int pos;
        final int base;
        Ndr(byte[] b, int pos, int base) {
            this.b = b;
            this.pos = pos;
            this.base = base;
        }
        void align(int n) {
            int off = (pos - base) % n;
            if (off != 0) {
                pos += n - off;
            }
        }
        void skip(int n) {
            pos += n;
        }
        int u16() {
            align(2);
            int v = (b[pos] & 0xff) | ((b[pos + 1] & 0xff) << 8);
            pos += 2;
            return v;
        }
        long u32() {
            align(4);
            long v = (b[pos] & 0xffL) | ((b[pos + 1] & 0xffL) << 8)
                | ((b[pos + 2] & 0xffL) << 16) | ((b[pos + 3] & 0xffL) << 24);
            pos += 4;
            return v;
        }
        RpcString rpcString() {
            u16();               // Length
            u16();               // MaximumLength
            long ptr = u32();    // Buffer
            return new RpcString(ptr);
        }
        /** Conformant+varying array of wchar: MaxCount(u32), Offset(u32), ActualCount(u32), chars. */
        void skipConformantVaryingWchar() {
            align(4);
            u32();               // MaxCount
            u32();               // Offset
            long actual = u32(); // ActualCount
            pos += (int) (actual * 2);
        }
        /** Same, but decodes the wchars as a UTF-16LE string (trailing NUL trimmed). */
        String readConformantVaryingWchar() {
            align(4);
            u32();               // MaxCount
            u32();               // Offset
            long actual = u32(); // ActualCount (number of wchars)
            StringBuilder sb = new StringBuilder((int) actual);
            for (int i = 0; i < actual; i++) {
                int ch = (b[pos] & 0xff) | ((b[pos + 1] & 0xff) << 8);
                pos += 2;
                if (ch != 0) {
                    sb.append((char) ch);
                }
            }
            return sb.toString();
        }
        /** RPC_SID (conformant): count(u32), Revision(u8), SubAuthCount(u8), IdAuth(6), SubAuth[count](u32). */
        String sid() {
            align(4);
            long count = u32();          // conformant SubAuthorityCount
            int revision = b[pos++] & 0xff;
            int subAuthCount = b[pos++] & 0xff;
            long idAuth = 0;
            for (int i = 0; i < 6; i++) {
                idAuth = (idAuth << 8) | (b[pos++] & 0xffL);
            }
            StringBuilder sb = new StringBuilder("S-").append(revision).append('-').append(idAuth);
            long n = Math.max(count, subAuthCount);
            for (int i = 0; i < n; i++) {
                sb.append('-').append(u32());
            }
            return sb.toString();
        }
    }

    /** Very small DER reader for the AD-IF-RELEVANT wrapper. */
    private static final class Der {
        final byte[] b;
        int pos;
        Der(byte[] b) {
            this.b = b;
        }
        int readByte() {
            return b[pos++];
        }
        int readLen() {
            int first = b[pos++] & 0xff;
            if ((first & 0x80) == 0) {
                return first;
            }
            int num = first & 0x7f;
            int len = 0;
            for (int i = 0; i < num; i++) {
                len = (len << 8) | (b[pos++] & 0xff);
            }
            return len;
        }
        int readSeqHeader() {
            int tag = b[pos++] & 0xff; // expect 0x30
            int len = readLen();
            return pos + len;
        }
        long readIntValue(int len) {
            long v = 0;
            for (int i = 0; i < len; i++) {
                v = (v << 8) | (b[pos++] & 0xff);
            }
            return v;
        }
        byte[] readBytes(int len) {
            byte[] out = new byte[len];
            System.arraycopy(b, pos, out, 0, len);
            pos += len;
            return out;
        }
    }

    private static String toHex(byte[] a) {
        StringBuilder sb = new StringBuilder(a.length * 2);
        for (byte x : a) {
            sb.append(Character.forDigit((x >> 4) & 0xf, 16)).append(Character.forDigit(x & 0xf, 16));
        }
        return sb.toString();
    }
}
