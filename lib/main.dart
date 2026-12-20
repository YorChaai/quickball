import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() => runApp(const MaterialApp(home: Home()));

class Home extends StatefulWidget {
  const Home({super.key});
  @override
  State<Home> createState() => _HomeState();
}

class _HomeState extends State<Home> with WidgetsBindingObserver {
  static const channel = MethodChannel('quickball/control');
  final seconds = TextEditingController(text: '5');
  bool overlay = false, media = false;
  String shape = 'circle';
  double opacity = 100;
  bool autoFade = true;
  final labels = const {
    'back': 'Mundur (durasi sendiri)',
    'play': 'Play',
    'pause': 'Pause',
    'playpause': 'Play / Pause (satu tombol)',
    'forward': 'Maju (durasi sendiri)',
    'back3': 'Mundur 3 detik',
    'forward3': 'Maju 3 detik',
    'back10': 'Mundur 10 detik',
    'forward10': 'Maju 10 detik',
    'back60': 'Mundur 1 menit',
    'forward60': 'Maju 1 menit',
    'settings': 'Pengaturan',
    'close': 'Tutup menu',
    'previous': 'Video sebelumnya (jika didukung)',
    'next': 'Video berikutnya (jika didukung)',
    'speed': 'Kecepatan 1× / 1,5× (eksperimen)',
  };
  List<String> order = [];
  Set<String> selected = {};
  List<String> slots = List.filled(14, '');
  String? placing;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    refresh(initial: true);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) refresh();
  }

  Future<void> refresh({bool initial = false}) async {
    final status = await channel.invokeMapMethod<String, dynamic>('status');
    if (!mounted || status == null) return;
    setState(() {
      overlay = status['overlay'] == true;
      media = status['media'] == true;
      if (initial) seconds.text = '${status['seconds']}';
      if (initial) {
        final saved = (status['actions'] as List<dynamic>?)?.cast<String>() ?? [];
        selected = saved.where(labels.containsKey).toSet();
        final savedSlots = (status['slots'] as List<dynamic>?)?.cast<String>() ?? [];
        final filled = savedSlots.where((s) => s.isNotEmpty).toList();
        if (savedSlots.length == 14 && filled.length == selected.length && filled.toSet().containsAll(selected)) {
          slots = List.of(savedSlots);
        } else {
          slots = List.filled(14, '');
          for (var i = 0; i < saved.length && i < 14; i++) {
            if (selected.contains(saved[i])) slots[i] = saved[i];
          }
        }
        shape = status['shape'] == 'square' ? 'square' : 'circle';
        opacity = ((status['opacity'] as int?) ?? 100).clamp(10, 100).toDouble();
        autoFade = status['autoFade'] != false;
        order = [...selected, ...labels.keys.where((key) => !selected.contains(key))];
      }
    });
  }

  Future<void> invoke(String name, [Map<String, dynamic>? args]) async {
    try {
      await channel.invokeMethod<void>(name, args);
    } on PlatformException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message ?? 'Terjadi kesalahan')));
    }
  }

  Future<bool> save() async {
    final n = int.tryParse(seconds.text);
    if (n == null || n < 1 || n > 600) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Masukkan angka 1 sampai 600 detik.')));
      return false;
    }
    if (selected.length < 4) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Pilih minimal 4 tombol.')));
      return false;
    }
    await invoke('save', {'seconds': n, 'actions': slots.where((s) => s.isNotEmpty).toList(), 'slots': slots, 'shape': shape, 'opacity': opacity.round(), 'autoFade': autoFade});
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Pengaturan disimpan. Tutup dan buka menu bola untuk memperbarui angka.')));
    return true;
  }

  void dropOnPreview(String dragged, int targetIndex) {
    setState(() {
      placing = null;
      final target = slots[targetIndex];
      if (dragged == target) return;
      final source = slots.indexOf(dragged);
      if (source >= 0) {
        slots[source] = target;
        slots[targetIndex] = dragged;
      } else if (target.isNotEmpty || selected.length < 9) {
        if (target.isNotEmpty) selected.remove(target);
        selected.add(dragged);
        slots[targetIndex] = dragged;
      }
    });
  }

  Widget preview() {
    const points = <(double, double)>[
      (0, -44), (44, -44), (44, 0), (44, 44), (0, 44),
      (0, -88), (88, -44), (88, 44), (0, 88),
      (44, -88), (88, -88), (88, 0), (44, 88), (88, 88),
    ];
    const radius = 88.0;
    const symbols = {
      'play': '▶', 'pause': 'Ⅱ', 'playpause': '⏯', 'settings': '⚙', 'close': '×',
      'previous': '|◀', 'next': '▶|', 'speed': '1.5×',
      'back3': '−3s', 'forward3': '+3s', 'back10': '−10s',
      'forward10': '+10s', 'back60': '−1m', 'forward60': '+1m',
    };
    Widget tile(String text, {bool main = false}) => Container(
      width: 40, height: 40,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: main ? const Color(0xff59636c) : const Color(0xff223038),
        borderRadius: BorderRadius.circular(shape == 'square' ? 8 : 40),
      ),
      child: Text(text, style: const TextStyle(color: Colors.white, fontSize: 13)),
    );
    return Container(
      height: radius * 2 + 48,
      clipBehavior: Clip.hardEdge,
      decoration: BoxDecoration(color: const Color(0xffe7eaf0), borderRadius: BorderRadius.circular(16)),
      child: LayoutBuilder(builder: (context, constraints) {
        const centerX = 24.0;
        final centerY = radius + 24;
        return Stack(children: [
          Positioned(left: centerX - 20, top: centerY - 20, child: tile('×', main: true)),
          for (var index = 0; index < points.length; index++)
            (() {
              final point = points[index];
              final xOffset = point.$1;
              final yOffset = point.$2;
              final id = slots[index].isEmpty ? null : slots[index];
              final text = id == 'back' ? '−${seconds.text}s' : id == 'forward' ? '+${seconds.text}s' : symbols[id] ?? '?';
              return Positioned(
                left: centerX + xOffset - 20,
                top: centerY + yOffset - 20,
                child: DragTarget<String>(
                  onWillAcceptWithDetails: (details) => details.data != id && (id != null || selected.contains(details.data) || selected.length < 9),
                  onAcceptWithDetails: (details) => dropOnPreview(details.data, index),
                  builder: (context, candidates, rejected) {
                    if (id == null) {
                      return GestureDetector(
                        onTap: placing == null ? null : () => dropOnPreview(placing!, index),
                        child: Container(
                        width: 40, height: 40,
                        alignment: Alignment.center,
                        decoration: BoxDecoration(
                          border: Border.all(color: candidates.isNotEmpty ? Colors.deepPurple : Colors.blueGrey.shade300),
                          borderRadius: BorderRadius.circular(shape == 'square' ? 8 : 40),
                          color: candidates.isNotEmpty ? Colors.deepPurple.shade100 : Colors.transparent,
                        ),
                          child: const Text('+', style: TextStyle(color: Colors.blueGrey)),
                        ),
                      );
                    }
                    return GestureDetector(
                      onTap: placing == null ? null : () => dropOnPreview(placing!, index),
                      child: LongPressDraggable<String>(
                      data: id,
                      feedback: Material(color: Colors.transparent, child: tile(text)),
                      childWhenDragging: Opacity(opacity: .3, child: tile(text)),
                      child: AnimatedScale(
                        scale: candidates.isNotEmpty ? 1.15 : 1,
                        duration: const Duration(milliseconds: 150),
                        child: tile(text),
                      ),
                      ),
                    );
                  },
                ),
              );
            })(),
        ]);
      }),
    );
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    seconds.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Quick Ball Video · Debug')),
    body: ListView(padding: const EdgeInsets.all(20), children: [
      const Text('Kontrol media aktif dari bola mengambang.', style: TextStyle(fontSize: 18)),
      const SizedBox(height: 16),
      FilledButton(onPressed: () async { if (await save()) await invoke('start'); }, child: const Text('Aktifkan Quick Ball')),
      OutlinedButton(onPressed: save, child: const Text('Simpan pengaturan')),
      OutlinedButton(onPressed: () => invoke('stop'), child: const Text('Matikan Quick Ball')),
      const SizedBox(height: 16),
      ListTile(title: const Text('1. Tampil di atas aplikasi lain'), subtitle: Text(overlay ? 'Sudah diizinkan' : 'Belum diizinkan'), trailing: const Icon(Icons.open_in_new), onTap: () => invoke('overlayPermission')),
      ListTile(title: const Text('2. Akses notifikasi / media'), subtitle: Text(media ? 'Sudah diizinkan' : 'Belum diizinkan'), trailing: const Icon(Icons.open_in_new), onTap: () => invoke('mediaPermission')),
      const Text('Akses notifikasi diperlukan untuk menemukan sesi media aktif. Izin ini dapat memberikan akses ke notifikasi aplikasi lain. Aplikasi ini tidak mengirim data ke server.'),
      const SizedBox(height: 16),
      Text('Opacity: ${opacity.round()}%'),
      Slider(
        value: opacity,
        min: 10,
        max: 100,
        divisions: 90,
        label: '${opacity.round()}%',
        onChanged: (value) => setState(() => opacity = value),
      ),
      SwitchListTile(
        title: const Text('Redup setelah 5 detik'),
        subtitle: const Text('Menu menutup dan bola menjadi 10%. Sentuh layar untuk menampilkan bola kembali jika didukung perangkat.'),
        value: autoFade,
        onChanged: (value) => setState(() => autoFade = value),
      ),
      TextField(controller: seconds, onChanged: (_) => setState(() {}), keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Lompat maju/mundur (1–600 detik)', border: OutlineInputBorder())),
      const SizedBox(height: 8),
      DropdownButtonFormField<String>(
        initialValue: shape,
        decoration: const InputDecoration(labelText: 'Bentuk Quick Ball', border: OutlineInputBorder()),
        items: const [
          DropdownMenuItem(value: 'circle', child: Text('Circle · tombol bulat')),
          DropdownMenuItem(value: 'square', child: Text('Square · tombol kotak')),
        ],
        onChanged: (value) => setState(() => shape = value ?? 'circle'),
      ),
      const SizedBox(height: 16),
      Text(placing == null ? 'Preview · seret fungsi dari daftar atau tukar tombol' : 'Dipilih: ${labels[placing]}. Ketuk posisi pada preview.'),
      const SizedBox(height: 8),
      preview(),
      const SizedBox(height: 16),
      Text('Tombol menu (${selected.length}/9)', style: Theme.of(context).textTheme.titleMedium),
      const Text('Pilih minimal 4 tombol. Tahan nama dan seret ke preview, atau ketuk nama lalu ketuk posisi di preview. Centang juga bisa digunakan.'),
      ReorderableListView.builder(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        buildDefaultDragHandles: false,
        itemCount: order.length,
        onReorderItem: (oldIndex, newIndex) => setState(() {
          final item = order.removeAt(oldIndex);
          order.insert(newIndex, item);
        }),
        itemBuilder: (context, index) {
          final key = order[index];
          return CheckboxListTile(
            key: ValueKey(key),
            value: selected.contains(key),
            title: LongPressDraggable<String>(
              data: key,
              feedback: Material(
                elevation: 4,
                borderRadius: BorderRadius.circular(8),
                child: Padding(padding: const EdgeInsets.all(12), child: Text(labels[key]!)),
              ),
              childWhenDragging: Opacity(opacity: .35, child: Text(labels[key]!)),
              child: InkWell(
                onTap: () => setState(() => placing = key),
                child: Text(labels[key]!),
              ),
            ),
            secondary: ReorderableDragStartListener(index: index, child: const Padding(padding: EdgeInsets.all(8), child: Icon(Icons.drag_handle))),
            onChanged: (value) => setState(() {
              if (value == true) {
                if (selected.length < 9) {
                  selected.add(key);
                  slots[slots.indexOf('')] = key;
                } else {
                  ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Maksimal 9 tombol. Hapus pilihan lain terlebih dahulu.')));
                }
              } else {
                selected.remove(key);
                final index = slots.indexOf(key);
                if (index >= 0) slots[index] = '';
              }
            }),
          );
        },
      ),
      const Text('Mulai putar video di aplikasi yang diinginkan, lalu ketuk bola. Jika ada beberapa media, jeda yang lain. Tidak semua aplikasi menyediakan play atau lompat lewat kontrol media Android.'),
    ]),
  );
}
