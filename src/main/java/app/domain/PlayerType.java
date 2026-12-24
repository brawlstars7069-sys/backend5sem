package app.domain;

public enum PlayerType {
    REGULAR {
        @Override
        public int getMaxComputers() {
            return 1;
        }

        @Override
        public boolean canAccess(ComputerType type) {
            return type == ComputerType.STANDARD;
        }

        @Override
        public double getDiscountPercent() {
            return 0.0;
        }
    },
    VIP {
        @Override
        public int getMaxComputers() {
            return 2;
        }

        @Override
        public boolean canAccess(ComputerType type) {
            return true;
        }

        @Override
        public double getDiscountPercent() {
            return 20.0;
        }
    };

    public abstract int getMaxComputers();

    public abstract boolean canAccess(ComputerType type);

    public abstract double getDiscountPercent();
}
