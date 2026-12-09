import Foundation
import CoreLocation
import Combine

enum ProximityBand {
    case immediate // < 0.5m (In hand / right next to you)
    case near      // 0.5m - 3.0m (In the room)
    case far       // > 3.0m (Down the hall / far)
    case unknown   // Searching / no signal

    var title: String {
        switch self {
        case .immediate: return "Right here with you!"
        case .near:      return "Nearby in the room"
        case .far:       return "Far away / out of sight"
        case .unknown:   return "Searching for Lil Bean..."
        }
    }

    var subtitle: String {
        switch self {
        case .immediate: return "Within arm's reach (< 0.5m)"
        case .near:      return "In your immediate area (~1–3m)"
        case .far:       return "Signals getting weaker (> 3m)"
        case .unknown:   return "Make sure Lil Bean is powered on"
        }
    }
}

final class BeaconRangingManager: NSObject, ObservableObject {
    static let shared = BeaconRangingManager()

    @Published var proximity: ProximityBand = .unknown
    @Published var accuracyMeters: Double = -1.0
    @Published var rssi: Int = 0
    @Published var isRanging: Bool = false

    private let locationManager = CLLocationManager()
    private var beaconRegion: CLBeaconRegion!
    private var identityConstraint: CLBeaconIdentityConstraint!

    override init() {
        super.init()
        let beaconUUID = ProtocolConstants.beaconProximityUUID
        self.identityConstraint = CLBeaconIdentityConstraint(uuid: beaconUUID, major: ProtocolConstants.beaconMajor)
        self.beaconRegion = CLBeaconRegion(beaconIdentityConstraint: identityConstraint, identifier: "com.lilbean.beacon")

        locationManager.delegate = self
        locationManager.requestWhenInUseAuthorization()
    }

    func startRanging() {
        guard CLLocationManager.isRangingAvailable() else { return }
        locationManager.startMonitoring(for: beaconRegion)
        locationManager.startRangingBeacons(satisfying: identityConstraint)
        isRanging = true
    }

    func stopRanging() {
        locationManager.stopRangingBeacons(satisfying: identityConstraint)
        locationManager.stopMonitoring(for: beaconRegion)
        isRanging = false
        proximity = .unknown
        accuracyMeters = -1
        rssi = 0
    }
}

extension BeaconRangingManager: CLLocationManagerDelegate {
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse:
            startRanging()
        default:
            stopRanging()
        }
    }

    func locationManager(_ manager: CLLocationManager, didRange beacons: [CLBeacon], satisfying beaconConstraint: CLBeaconIdentityConstraint) {
        guard let nearest = beacons.first else {
            DispatchQueue.main.async {
                self.proximity = .unknown
                self.accuracyMeters = -1.0
            }
            return
        }

        DispatchQueue.main.async {
            self.rssi = nearest.rssi
            self.accuracyMeters = nearest.accuracy

            switch nearest.proximity {
            case .immediate:
                self.proximity = .immediate
            case .near:
                self.proximity = .near
            case .far:
                self.proximity = .far
            case .unknown:
                self.proximity = .unknown
            @unknown default:
                self.proximity = .unknown
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didEnterRegion region: CLRegion) {
        startRanging()
    }

    func locationManager(_ manager: CLLocationManager, didExitRegion region: CLRegion) {
        DispatchQueue.main.async {
            self.proximity = .unknown
            self.accuracyMeters = -1.0
        }
    }
}
