import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() {
  runApp(const MyApp());
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'Stop Sosmed Pro',
      theme: ThemeData(
        primarySwatch: Colors.indigo,
        useMaterial3: true,
      ),
      home: const HomePage(),
    );
  }
}

// Menyatukan HomePage dengan State agar tidak error "Undefine"
class HomePage extends StatefulWidget {
  const HomePage({super.key});

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  // MethodChannel disesuaikan dengan MainActivity.kt Mas
  static const platform = MethodChannel('stop_sosmed/control');

  int totalMs = 0;
  String currentApp = '-';
  bool isMonitoring = false;
  
  // Variabel penampung status izin dari Native
  bool isAccessibilityEnabled = false;
  bool isUsageAccessEnabled = false;
  // Variabel penampung durasi pilihan user (dalam menit)
  int selectedReminder = 30;
  int selectedClose = 60;

  Timer? refreshTimer;

  @override
  void initState() {
    super.initState();
    refreshStatus();
    // Refresh otomatis setiap 2 detik sesuai sistem asli
    refreshTimer = Timer.periodic(const Duration(seconds: 2), (_) => refreshStatus());
  }

  @override
  void dispose() {
    refreshTimer?.cancel();
    super.dispose();
  }

  // Mengambil data dari AppMonitorService.getStatus(this) di MainActivity.kt
  Future<void> refreshStatus() async {
    try {
      final Map? status = await platform.invokeMethod('getStatus');
      if (status != null) {
        setState(() {
          totalMs = (status['totalMs'] ?? 0) as int;
          currentApp = (status['currentApp'] ?? '-') as String;
          isMonitoring = (status['isMonitoring'] ?? false) as bool;
          // Mengambil status izin dari Map yang dikirim Native
          isAccessibilityEnabled = (status['isAccessibility'] ?? false) as bool;
          isUsageAccessEnabled = (status['isUsageAccess'] ?? false) as bool;
        });
      }
    } on PlatformException {
      // Mengabaikan jika native belum siap (saat booting)
    }
  }

  String formatMinutes(int ms) {
    final minutes = (ms / 60000).floor();
    final seconds = ((ms % 60000) / 1000).floor();
    return '$minutes menit ${seconds}s';
  }

  // --- Fungsi Action Sistem Asli ---
  // Ganti baris startMonitoring yang lama dengan ini:
  Future<void> startMonitoring() async {
    await platform.invokeMethod('startMonitoring', {
      'reminder': selectedReminder,
      'close': selectedClose,
    });
    await refreshStatus();
  }
  Future<void> stopMonitoring() async => await platform.invokeMethod('stopMonitoring');
  Future<void> openAccessibility() async => await platform.invokeMethod('openAccessibilitySettings');
  Future<void> openUsage() async => await platform.invokeMethod('openUsageSettings');
  Future<void> resetToday() async => await platform.invokeMethod('resetToday');

  @override
  Widget build(BuildContext context) {
    // Logika pengunci: Tombol START hanya aktif jika langkah 1 & 2 selesai
    bool canStart = isAccessibilityEnabled && isUsageAccessEnabled;

    return Scaffold(
      backgroundColor: const Color(0xFFF5F7FA),
      appBar: AppBar(
        title: const Text('Stop Sosmed Pro', style: TextStyle(fontWeight: FontWeight.bold, color: Colors.white)),
        backgroundColor: Colors.indigo,
        elevation: 0,
        centerTitle: true,
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _buildSectionTitle("Langkah Persiapan"),
            const SizedBox(height: 10),
            
            // Step 1: Accessibility
            _buildPermissionCard(
              title: "1. Izin Aksesibilitas",
              subtitle: "Wajib untuk fitur auto-close ke HOME",
              icon: Icons.accessibility_new,
              isActive: isAccessibilityEnabled,
              onTap: openAccessibility,
            ),
            
            // Step 2: Usage Access
            _buildPermissionCard(
              title: "2. Akses Penggunaan",
              subtitle: "Wajib untuk menghitung durasi aplikasi",
              icon: Icons.bar_chart_rounded,
              isActive: isUsageAccessEnabled,
              onTap: openUsage,
            ),

            const SizedBox(height: 30),
            _buildSectionTitle("Kontrol & Statistik"),
            const SizedBox(height: 10),

            // Card Utama
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(20),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withOpacity(0.05), 
                    blurRadius: 10,
                    offset: const Offset(0, 5)
                  )
                ],
              ),
              child: Column(
                children: [
                  _buildStatRow("Status Service", isMonitoring ? "AKTIF" : "NONAKTIF", isMonitoring ? Colors.green : Colors.red),
                  const Divider(height: 30),
                  _buildStatRow("Total Durasi Hari Ini", formatMinutes(totalMs), Colors.indigo),
                  const Divider(height: 30),
                  _buildStatRow("App Terdeteksi", currentApp, Colors.orange),
                  
                  const SizedBox(height: 30),
                  // --- UI TAMBAHAN UNTUK ATUR WAKTU ---
               if (!isMonitoring) ...[
                 const Divider(height: 30),
                 const Text("Atur Batas Waktu (Menit)", style: TextStyle(fontWeight: FontWeight.bold, color: Colors.indigo)),
                 const SizedBox(height: 10),
                 Row(
                   children: [
                     Expanded(
                       child: DropdownButtonFormField<int>(
                         value: selectedReminder,
                         decoration: InputDecoration(labelText: 'Reminder', border: OutlineInputBorder(borderRadius: BorderRadius.circular(10))),
                         items: [10, 20, 30, 45].map((int val) => DropdownMenuItem(value: val, child: Text('$val Menit'))).toList(),
                         onChanged: (val) => setState(() => selectedReminder = val!),
                       ),
                     ),
                     const SizedBox(width: 15),
                     Expanded(
                       child: DropdownButtonFormField<int>(
                         value: selectedClose,
                         decoration: InputDecoration(labelText: 'Auto Close', border: OutlineInputBorder(borderRadius: BorderRadius.circular(10))),
                         items: [15, 30, 60, 90].map((int val) => DropdownMenuItem(value: val, child: Text('$val Menit'))).toList(),
                         onChanged: (val) => setState(() => selectedClose = val!),
                       ),
                     ),
                   ],
                 ),
                 const SizedBox(height: 20),
               ],
               // --- AKHIR UI TAMBAHAN ---
                  Row(
                    children: [
                      // Tombol START (Hanya aktif jika canStart == true)
                      Expanded(
                        child: ElevatedButton.icon(
                          onPressed: canStart && !isMonitoring ? startMonitoring : null, 
                          icon: const Icon(Icons.play_arrow),
                          label: const Text("START"),
                          style: ElevatedButton.styleFrom(
                            backgroundColor: Colors.green,
                            foregroundColor: Colors.white,
                            disabledBackgroundColor: Colors.grey.shade300,
                            padding: const EdgeInsets.symmetric(vertical: 15),
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                          ),
                        ),
                      ),
                      const SizedBox(width: 15),
                      // Tombol STOP
                      Expanded(
                        child: ElevatedButton.icon(
                          onPressed: isMonitoring ? stopMonitoring : null,
                          icon: const Icon(Icons.stop),
                          label: const Text("STOP"),
                          style: ElevatedButton.styleFrom(
                            backgroundColor: Colors.redAccent,
                            foregroundColor: Colors.white,
                            padding: const EdgeInsets.symmetric(vertical: 15),
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 15),
                  if (!canStart) 
                    const Text(
                      "* Selesaikan langkah 1 & 2 untuk mengaktifkan tombol START",
                      textAlign: TextAlign.center,
                      style: TextStyle(color: Colors.red, fontSize: 11, fontWeight: FontWeight.w500),
                    )
                ],
              ),
            ),

            const SizedBox(height: 30),
            Center(
              child: OutlinedButton.icon(
                onPressed: resetToday,
                icon: const Icon(Icons.refresh),
                label: const Text("Reset Data Statistika"),
                style: OutlinedButton.styleFrom(
                  foregroundColor: Colors.grey,
                  side: const BorderSide(color: Colors.grey),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSectionTitle(String title) {
    return Text(title, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.bold, color: Colors.indigo));
  }

  Widget _buildStatRow(String label, String value, Color color) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Text(label, style: const TextStyle(color: Colors.black54, fontWeight: FontWeight.w500)),
        Text(value, style: TextStyle(color: color, fontWeight: FontWeight.bold, fontSize: 15)),
      ],
    );
  }

  Widget _buildPermissionCard({
    required String title,
    required String subtitle,
    required IconData icon,
    required bool isActive,
    required VoidCallback onTap,
  }) {
    return Card(
      elevation: 0,
      margin: const EdgeInsets.only(bottom: 10),
      color: isActive ? Colors.green.withOpacity(0.05) : Colors.white,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(15),
        side: BorderSide(color: isActive ? Colors.green.shade200 : Colors.transparent),
      ),
      child: ListTile(
        onTap: onTap,
        leading: CircleAvatar(
          backgroundColor: isActive ? Colors.green : Colors.grey.shade100,
          child: Icon(icon, color: isActive ? Colors.white : Colors.grey),
        ),
        title: Text(title, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 14)),
        subtitle: Text(subtitle, style: const TextStyle(fontSize: 11)),
        trailing: Icon(
          isActive ? Icons.check_circle : Icons.arrow_forward_ios_rounded,
          color: isActive ? Colors.green : Colors.grey,
          size: 18,
        ),
      ),
    );
  }
}