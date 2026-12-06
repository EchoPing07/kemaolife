//go:build ignore

// gen_rsrc.go 把 ui/assets/icon.ico 打包为 Windows COFF 资源对象（.syso），
// 使 go build 产出的 kemaolife-desktop.exe 自带 PE 图标资源（RT_ICON / RT_GROUP_ICON），
// 资源管理器、桌面快捷方式、开始菜单与 Windows「已安装的应用」都能直接读取 exe 图标。
//
// 纯标准库实现（无第三方依赖、无外部工具链），输出确定性字节：
//
//	go generate ./cmd/kemaolife-desktop
package main

import (
	"bytes"
	"encoding/binary"
	"fmt"
	"os"
)

const (
	coffMachineAMD64 = 0x8664
	coffMachineARM64 = 0xAA64

	// COFF 32-bit image-relative (RVA) relocation types for .rsrc DataEntry.OffsetToData.
	relAMD64Addr32NB = 0x0003
	relARM64Addr32NB = 0x0002

	// Win32 resource types & default language (en-US).
	rtIcon      = 3
	rtGroupIcon = 14
	langNeutral = 0x0409

	// Section characteristics: IMAGE_SCN_CNT_INITIALIZED_DATA | IMAGE_SCN_MEM_READ.
	scnRsrcFlags = 0x40000040
	// Symbol storage class: IMAGE_SYM_CLASS_STATIC.
	symClassStatic = 3
)

type icoEntry struct {
	width      byte
	height     byte
	colorCount byte
	reserved   byte
	planes     uint16
	bitCount   uint16
	bytesInRes uint32
	data       []byte
}

func main() {
	icoBytes, err := os.ReadFile("ui/assets/icon.ico")
	if err != nil {
		fatalf("读取 ui/assets/icon.ico 失败: %v", err)
	}
	entries, err := parseICO(icoBytes)
	if err != nil {
		fatalf("解析 icon.ico 失败: %v", err)
	}

	targets := []struct {
		file      string
		machine   uint16
		relocType uint16
	}{
		{"rsrc_windows_amd64.syso", coffMachineAMD64, relAMD64Addr32NB},
		{"rsrc_windows_arm64.syso", coffMachineARM64, relARM64Addr32NB},
	}

	for _, t := range targets {
		obj, err := buildIconCOFF(entries, t.machine, t.relocType)
		if err != nil {
			fatalf("生成 %s 失败: %v", t.file, err)
		}
		if err := os.WriteFile(t.file, obj, 0o644); err != nil {
			fatalf("写入 %s 失败: %v", t.file, err)
		}
	}
}

func fatalf(format string, args ...any) {
	fmt.Fprintf(os.Stderr, format+"\n", args...)
	os.Exit(1)
}

func parseICO(raw []byte) ([]icoEntry, error) {
	if len(raw) < 6 {
		return nil, fmt.Errorf("ico 头长度不足: %d", len(raw))
	}
	reserved := binary.LittleEndian.Uint16(raw[0:2])
	typ := binary.LittleEndian.Uint16(raw[2:4])
	count := int(binary.LittleEndian.Uint16(raw[4:6]))
	if reserved != 0 || typ != 1 || count == 0 {
		return nil, fmt.Errorf("无效 ico 头: reserved=%d type=%d count=%d", reserved, typ, count)
	}
	if len(raw) < 6+count*16 {
		return nil, fmt.Errorf("ico 目录表截断")
	}

	entries := make([]icoEntry, 0, count)
	for i := 0; i < count; i++ {
		off := 6 + i*16
		size := binary.LittleEndian.Uint32(raw[off+8 : off+12])
		imgOff := binary.LittleEndian.Uint32(raw[off+12 : off+16])
		end := uint64(imgOff) + uint64(size)
		if size == 0 || end > uint64(len(raw)) {
			return nil, fmt.Errorf("第 %d 帧越界: offset=%d size=%d total=%d", i+1, imgOff, size, len(raw))
		}
		frame := make([]byte, size)
		copy(frame, raw[imgOff:end])
		entries = append(entries, icoEntry{
			width:      raw[off],
			height:     raw[off+1],
			colorCount: raw[off+2],
			reserved:   raw[off+3],
			planes:     binary.LittleEndian.Uint16(raw[off+4 : off+6]),
			bitCount:   binary.LittleEndian.Uint16(raw[off+6 : off+8]),
			bytesInRes: size,
			data:       frame,
		})
	}
	return entries, nil
}

// buildGroupIcon 构造 RT_GROUP_ICON 负载（GRPICONDIR + GRPICONDIRENTRY[N]），
// 与 .ico 的唯一差异是每条目录项尾部由 4 字节 offset 改为 2 字节资源 ID（1..N）。
func buildGroupIcon(entries []icoEntry) []byte {
	var buf bytes.Buffer
	_ = binary.Write(&buf, binary.LittleEndian, uint16(0)) // idReserved
	_ = binary.Write(&buf, binary.LittleEndian, uint16(1)) // idType = ICON
	_ = binary.Write(&buf, binary.LittleEndian, uint16(len(entries)))
	for i, e := range entries {
		planes := e.planes
		if planes == 0 {
			planes = 1
		}
		buf.WriteByte(e.width)
		buf.WriteByte(e.height)
		buf.WriteByte(e.colorCount)
		buf.WriteByte(0)
		_ = binary.Write(&buf, binary.LittleEndian, planes)
		_ = binary.Write(&buf, binary.LittleEndian, e.bitCount)
		_ = binary.Write(&buf, binary.LittleEndian, e.bytesInRes)
		_ = binary.Write(&buf, binary.LittleEndian, uint16(i+1)) // nID
	}
	return buf.Bytes()
}

type resLeaf struct {
	id   uint32
	data []byte
}

type resTypeGroup struct {
	typeID uint32
	leaves []resLeaf
}

// buildRsrcSection 按 PE 资源目录三层树（Type -> ID -> Lang）序列化 .rsrc 节，
// 同时返回每个 IMAGE_RESOURCE_DATA_ENTRY.OffsetToData 在 .rsrc 内的偏移，用于生成重定位项。
func buildRsrcSection(groups []resTypeGroup) (sec []byte, relocOffsets []uint32) {
	const (
		dirHeaderSize = 16
		dirEntrySize  = 8
		dataEntrySize = 16
		subdirFlag    = 0x80000000
	)

	// 1. 计算各层表偏移（所有偏移相对 .rsrc 节起点）。
	rootSize := dirHeaderSize + len(groups)*dirEntrySize
	typeDirOffs := make([]uint32, len(groups))
	cursor := uint32(rootSize)
	totalLeaves := 0
	for i, g := range groups {
		typeDirOffs[i] = cursor
		cursor += uint32(dirHeaderSize + len(g.leaves)*dirEntrySize)
		totalLeaves += len(g.leaves)
	}

	langDirOffs := make([]uint32, totalLeaves)
	for i := 0; i < totalLeaves; i++ {
		langDirOffs[i] = cursor
		cursor += uint32(dirHeaderSize + dirEntrySize)
	}

	dataEntryOffs := make([]uint32, totalLeaves)
	for i := 0; i < totalLeaves; i++ {
		dataEntryOffs[i] = cursor
		cursor += dataEntrySize
	}

	// 资源数据按 4 字节对齐摆放。
	payloadOffs := make([]uint32, 0, totalLeaves)
	for _, g := range groups {
		for _, leaf := range g.leaves {
			cursor = align4(cursor)
			payloadOffs = append(payloadOffs, cursor)
			cursor += uint32(len(leaf.data))
		}
	}
	totalSize := align4(cursor)

	buf := bytes.NewBuffer(make([]byte, 0, totalSize))
	writeDirHeader := func(numIDEntries uint16) {
		_ = binary.Write(buf, binary.LittleEndian, uint32(0)) // Characteristics
		_ = binary.Write(buf, binary.LittleEndian, uint32(0)) // TimeDateStamp
		_ = binary.Write(buf, binary.LittleEndian, uint16(0)) // MajorVersion
		_ = binary.Write(buf, binary.LittleEndian, uint16(0)) // MinorVersion
		_ = binary.Write(buf, binary.LittleEndian, uint16(0)) // NumberOfNamedEntries
		_ = binary.Write(buf, binary.LittleEndian, numIDEntries)
	}
	writeDirEntry := func(id, offset uint32) {
		_ = binary.Write(buf, binary.LittleEndian, id)
		_ = binary.Write(buf, binary.LittleEndian, offset)
	}

	// Root directory (Type level, must be sorted by ID ascending: 3 < 14).
	writeDirHeader(uint16(len(groups)))
	for i, g := range groups {
		writeDirEntry(g.typeID, subdirFlag|typeDirOffs[i])
	}

	// Type directories (Name/ID level).
	leafIdx := 0
	for _, g := range groups {
		writeDirHeader(uint16(len(g.leaves)))
		for _, leaf := range g.leaves {
			writeDirEntry(leaf.id, subdirFlag|langDirOffs[leafIdx])
			leafIdx++
		}
	}

	// Language directories.
	for i := 0; i < totalLeaves; i++ {
		writeDirHeader(1)
		writeDirEntry(langNeutral, dataEntryOffs[i])
	}

	// IMAGE_RESOURCE_DATA_ENTRY entries; OffsetToData needs an ADDR32NB relocation.
	relocOffsets = make([]uint32, 0, totalLeaves)
	leafIdx = 0
	for _, g := range groups {
		for _, leaf := range g.leaves {
			relocOffsets = append(relocOffsets, uint32(buf.Len()))
			_ = binary.Write(buf, binary.LittleEndian, payloadOffs[leafIdx]) // OffsetToData (relocated to RVA)
			_ = binary.Write(buf, binary.LittleEndian, uint32(len(leaf.data)))
			_ = binary.Write(buf, binary.LittleEndian, uint32(0)) // CodePage
			_ = binary.Write(buf, binary.LittleEndian, uint32(0)) // Reserved
			leafIdx++
		}
	}

	// Raw resource payloads.
	for _, g := range groups {
		for _, leaf := range g.leaves {
			for buf.Len()%4 != 0 {
				buf.WriteByte(0)
			}
			buf.Write(leaf.data)
		}
	}
	for buf.Len()%4 != 0 {
		buf.WriteByte(0)
	}

	return buf.Bytes(), relocOffsets
}

func buildIconCOFF(entries []icoEntry, machine, relocType uint16) ([]byte, error) {
	iconLeaves := make([]resLeaf, len(entries))
	for i, e := range entries {
		iconLeaves[i] = resLeaf{id: uint32(i + 1), data: e.data}
	}
	groups := []resTypeGroup{
		{typeID: rtIcon, leaves: iconLeaves},
		{typeID: rtGroupIcon, leaves: []resLeaf{{id: 1, data: buildGroupIcon(entries)}}},
	}

	rsrcData, relocOffs := buildRsrcSection(groups)
	if len(relocOffs) > 0xFFFF {
		return nil, fmt.Errorf("重定位数量超出 COFF 16 位上限: %d", len(relocOffs))
	}

	const (
		coffHeaderSize = 20
		secHeaderSize  = 40
		relocEntrySize = 10
	)
	rawDataOff := uint32(coffHeaderSize + secHeaderSize)
	relocOff := rawDataOff + uint32(len(rsrcData))
	symTabOff := relocOff + uint32(len(relocOffs)*relocEntrySize)

	var out bytes.Buffer

	// 1. COFF File Header (20 bytes)
	_ = binary.Write(&out, binary.LittleEndian, machine)
	_ = binary.Write(&out, binary.LittleEndian, uint16(1)) // NumberOfSections
	_ = binary.Write(&out, binary.LittleEndian, uint32(0)) // TimeDateStamp (deterministic)
	_ = binary.Write(&out, binary.LittleEndian, symTabOff) // PointerToSymbolTable
	_ = binary.Write(&out, binary.LittleEndian, uint32(1)) // NumberOfSymbols
	_ = binary.Write(&out, binary.LittleEndian, uint16(0)) // SizeOfOptionalHeader
	_ = binary.Write(&out, binary.LittleEndian, uint16(0)) // Characteristics

	// 2. Section Header ".rsrc" (40 bytes)
	var secName [8]byte
	copy(secName[:], ".rsrc")
	out.Write(secName[:])
	_ = binary.Write(&out, binary.LittleEndian, uint32(0))              // VirtualSize (0 in COFF obj)
	_ = binary.Write(&out, binary.LittleEndian, uint32(0))              // VirtualAddress
	_ = binary.Write(&out, binary.LittleEndian, uint32(len(rsrcData)))  // SizeOfRawData
	_ = binary.Write(&out, binary.LittleEndian, rawDataOff)             // PointerToRawData
	_ = binary.Write(&out, binary.LittleEndian, relocOff)               // PointerToRelocations
	_ = binary.Write(&out, binary.LittleEndian, uint32(0))              // PointerToLinenumbers
	_ = binary.Write(&out, binary.LittleEndian, uint16(len(relocOffs))) // NumberOfRelocations
	_ = binary.Write(&out, binary.LittleEndian, uint16(0))              // NumberOfLinenumbers
	_ = binary.Write(&out, binary.LittleEndian, uint32(scnRsrcFlags))   // Characteristics

	// 3. Section Raw Data (.rsrc)
	out.Write(rsrcData)

	// 4. Relocations (10 bytes each), targeting symbol #0 (".rsrc").
	for _, off := range relocOffs {
		_ = binary.Write(&out, binary.LittleEndian, off)
		_ = binary.Write(&out, binary.LittleEndian, uint32(0)) // SymbolTableIndex = 0 (".rsrc")
		_ = binary.Write(&out, binary.LittleEndian, relocType)
	}

	// 5. Symbol Table: 1 static section symbol for ".rsrc" (18 bytes) + empty string table (4 bytes).
	out.Write(secName[:])
	_ = binary.Write(&out, binary.LittleEndian, uint32(0)) // Value
	_ = binary.Write(&out, binary.LittleEndian, int16(1))  // SectionNumber (1-based)
	_ = binary.Write(&out, binary.LittleEndian, uint16(0)) // Type
	out.WriteByte(symClassStatic)                          // StorageClass
	out.WriteByte(0)                                       // NumberOfAuxSymbols
	_ = binary.Write(&out, binary.LittleEndian, uint32(4)) // String table size (minimum 4)

	return out.Bytes(), nil
}

func align4(n uint32) uint32 {
	return (n + 3) &^ 3
}
