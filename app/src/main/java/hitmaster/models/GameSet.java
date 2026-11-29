package hitmaster.models;

import java.util.List;

import hitmaster.services.Database;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

public class GameSet {
    public int id;
    public String name;
    public String region;
    public String desc;
    public String img;
    public String icon;
    public String csv;
    public String version;
    public boolean isActive;

    public GameSet() {}

    public GameSet(int id, String name, String region, String desc, String image, String icon, String csv, String version, boolean isActive) {
        this.id = id;
        this.name = name;
        this.region = region;
        this.desc = desc;
        this.img = image;
        this.icon = icon;
        this.csv = csv;
        this.version = version;
        this.isActive = isActive;
    }

    public ImageView getImage() {
        try {
            return new ImageView(
                new Image(getClass().getResourceAsStream("/setImages/" + img),
                500,
                500,
                true,
                true)
            );
        }
        catch (Exception e) {
            return new ImageView();
        }
    }

    public ImageView getIcon() {
        return new ImageView(
            new Image(getClass().getResourceAsStream("/icons/set-icons/" + icon),
            18,
            18,
            true,
            true)
        );
    }

    public List<Song> getSongs() {
        return Database.getInstance().getSongsBySetId(id);
    }
}
