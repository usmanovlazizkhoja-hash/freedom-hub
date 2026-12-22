import SwiftUI

extension Color {
    init(hex: String) {
        let value = UInt32(hex, radix: 16) ?? 0x475569
        self.init(red: Double(value >> 16 & 0xFF) / 255, green: Double(value >> 8 & 0xFF) / 255,
                  blue: Double(value & 0xFF) / 255)
    }
}

/// Our own tile with a letter. Logos of the services are not used on purpose.
struct ServiceTile: View {
    let service: Service
    @ScaledMetric private var size: CGFloat

    init(_ service: Service, size: CGFloat = 52) {
        self.service = service
        _size = ScaledMetric(wrappedValue: size)
    }

    var body: some View {
        RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
            .fill(Color(hex: service.color).gradient)
            .frame(width: size, height: size)
            .overlay {
                Text(service.name.prefix(1).uppercased())
                    .font(.system(size: size * 0.46, weight: .bold, design: .rounded))
                    .foregroundStyle(.white)
            }
            .accessibilityHidden(true)
    }
}

struct Card: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(14)
            .background(Color(.surface), in: .rect(cornerRadius: 18))
    }
}

extension View {
    func card() -> some View { modifier(Card()) }

    func screen() -> some View {
        scrollContentBackground(.hidden)
            .background(Color(.background).ignoresSafeArea())
    }
}
